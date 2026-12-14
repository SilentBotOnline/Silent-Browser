<?php
declare(strict_types=1);

ini_set('display_errors', '0');
ini_set('log_errors', '1');
error_reporting(E_ALL);

header_remove('X-Powered-By');
header('Content-Type: application/json; charset=utf-8');
header('X-Content-Type-Options: nosniff');
header('X-Frame-Options: DENY');
header('Referrer-Policy: strict-origin-when-cross-origin');
header('Permissions-Policy: geolocation=(), microphone=(), camera=()');
header('Strict-Transport-Security: max-age=31536000; includeSubDomains; preload');
header('Cache-Control: no-store, no-cache, must-revalidate, max-age=0');
header('Pragma: no-cache');

const MAX_FEED_PAGES = 25;
const FEED_CACHE_TTL_SEC = 300;
const MAX_2FA_ATTEMPTS = 5;
const ALLOWED_THEMES = ['white', 'black', 'midnight'];

$origin = $_SERVER['HTTP_ORIGIN'] ?? '';
$allowedOrigins = [
    'https://browser.silentbot.online',
    'https://silentbrowser.silentbot.online',
    'https://silentbot.online/silentbrowser',
    'http://localhost',
    'http://127.0.0.1',
];
if ($origin !== '' && in_array($origin, $allowedOrigins, true)) {
    header('Access-Control-Allow-Origin: ' . $origin);
    header('Vary: Origin');
    header('Access-Control-Allow-Credentials: true');
}
header('Access-Control-Allow-Methods: GET, POST, OPTIONS');
header('Access-Control-Allow-Headers: Content-Type, Authorization, X-Requested-With, X-Admin-Token');

if (($_SERVER['REQUEST_METHOD'] ?? 'GET') === 'OPTIONS') {
    http_response_code(204);
    exit;
}

function sb_load_env(string $path): array
{
    if (!@is_readable($path)) {
        return [];
    }
    $vars = [];
    $lines = @file($path, FILE_IGNORE_NEW_LINES | FILE_SKIP_EMPTY_LINES);
    if ($lines === false) {
        return [];
    }
    foreach ($lines as $line) {
        $trimmed = trim($line);
        if ($trimmed === '' || str_starts_with($trimmed, '#')) {
            continue;
        }
        $parts = explode('=', $trimmed, 2);
        if (count($parts) !== 2) {
            continue;
        }
        $key = trim($parts[0]);
        $val = trim($parts[1]);
        if (
            (str_starts_with($val, '"') && str_ends_with($val, '"')) ||
            (str_starts_with($val, "'") && str_ends_with($val, "'"))
        ) {
            $val = substr($val, 1, -1);
        }
        $vars[$key] = $val;
    }
    return $vars;
}

$envCandidates = [
    __DIR__ . '/.env',
    dirname(__DIR__) . '/.env',
    dirname(__DIR__, 2) . '/.env',
];
$env = [];
foreach ($envCandidates as $candidate) {
    $loaded = sb_load_env($candidate);
    if (!empty($loaded)) {
        $env = array_merge($loaded, $env);
    }
}

function sb_env(array $env, array $keys, string $default = ''): string
{
    foreach ($keys as $k) {
        if (isset($env[$k]) && $env[$k] !== '') {
            return (string)$env[$k];
        }
        $g = getenv($k);
        if ($g !== false && $g !== '') {
            return (string)$g;
        }
    }
    return $default;
}

$httpHost = preg_replace('/[^a-zA-Z0-9.-]/', '', (string)($_SERVER['HTTP_HOST'] ?? 'browser.silentbot.online'));
$portalUrl = rtrim(sb_env($env, ['SILENT_PORTAL_URL', 'APP_URL'], 'https://' . ($httpHost !== '' ? $httpHost : 'browser.silentbot.online')), '/') . '/';
$webhookSecret = sb_env($env, ['HOSTINGER_WEBHOOK_SECRET', 'WEBHOOK_SECRET'], '');
$adminToken = sb_env($env, ['WEBHOOK_ADMIN_TOKEN'], $webhookSecret);

$dbHost = sb_env($env, ['DB_HOST', 'SILENT_DB_HOST'], 'localhost');
$dbPort = (int)sb_env($env, ['DB_PORT', 'SILENT_DB_PORT'], '3306');
$dbName = sb_env($env, ['DB_NAME', 'SILENT_DB_NAME'], '');
$dbUser = sb_env($env, ['DB_USER', 'SILENT_DB_USER'], '');
$dbPass = sb_env($env, ['DB_PASS', 'SILENT_DB_PASS'], '');

$smtpHost = sb_env($env, ['SMTP_HOST', 'SILENT_SMTP_HOST'], 'smtp.hostinger.com');
$smtpPort = (int)sb_env($env, ['SMTP_PORT', 'SILENT_SMTP_PORT'], '465');
$smtpUser = sb_env($env, ['SMTP_USER', 'SILENT_SMTP_USER'], 'support@silentbrowser.silentbot.online');
$smtpPass = sb_env($env, ['SMTP_PASS', 'SILENT_SMTP_PASS'], '');

/**
 * File-backed sliding-window rate limiter protecting SMTP, auth, and 2FA endpoints
 */
function sb_rate_limit_check(string $bucket, string $identifier, int $maxHits, int $windowSec, bool $increment = true): bool
{
    $safeBucket = preg_replace('/[^a-zA-Z0-9_-]/', '', $bucket);
    $hash = hash('sha256', $safeBucket . ':' . strtolower(trim($identifier)));
    $file = sys_get_temp_dir() . '/sb_rl_' . $hash . '.json';
    $now = time();

    $fp = @fopen($file, 'c+');
    if (!$fp) {
        return true;
    }
    flock($fp, LOCK_EX);
    $raw = stream_get_contents($fp);
    $hits = is_string($raw) && $raw !== '' ? json_decode($raw, true) : [];
    if (!is_array($hits)) {
        $hits = [];
    }

    $hits = array_values(array_filter($hits, static fn($ts): bool => is_int($ts) && ($now - $ts) < $windowSec));
    $allowed = count($hits) < $maxHits;

    if ($allowed && $increment) {
        $hits[] = $now;
    }

    ftruncate($fp, 0);
    rewind($fp);
    fwrite($fp, json_encode($hits));
    fflush($fp);
    flock($fp, LOCK_UN);
    fclose($fp);

    return $allowed;
}

function sb_rate_limit_reset(string $bucket, string $identifier): void
{
    $safeBucket = preg_replace('/[^a-zA-Z0-9_-]/', '', $bucket);
    $hash = hash('sha256', $safeBucket . ':' . strtolower(trim($identifier)));
    $file = sys_get_temp_dir() . '/sb_rl_' . $hash . '.json';
    if (is_file($file)) {
        @unlink($file);
    }
}

function sb_get_authorization_header(): string
{
    return (string)($_SERVER['HTTP_AUTHORIZATION'] ?? $_SERVER['REDIRECT_HTTP_AUTHORIZATION'] ?? '');
}

function sb_verify_admin_token(string $expectedToken): bool
{
    if ($expectedToken === '') {
        return false;
    }
    $auth = sb_get_authorization_header();
    $bearer = stripos($auth, 'Bearer ') === 0 ? trim(substr($auth, 7)) : trim($auth);

    $candidates = [
        (string)($_SERVER['HTTP_X_ADMIN_TOKEN'] ?? ''),
        (string)($_SERVER['HTTP_X_WEBHOOK_KEY'] ?? ''),
        (string)($_SERVER['HTTP_X_API_KEY'] ?? ''),
        $bearer,
        (string)($_GET['token'] ?? $_GET['key'] ?? ''),
    ];

    foreach ($candidates as $candidate) {
        $clean = trim($candidate);
        if ($clean !== '' && hash_equals($expectedToken, $clean)) {
            return true;
        }
    }
    return false;
}

function sb_get_pdo(string $host, int $port, string $name, string $user, string $pass): ?PDO
{
    static $pdo = null;
    static $attempted = false;
    if ($attempted) {
        return $pdo;
    }
    $attempted = true;
    if ($name === '' || $user === '' || $pass === '') {
        return null;
    }
    try {
        $dsn = sprintf('mysql:host=%s;port=%d;dbname=%s;charset=utf8mb4', $host, $port, $name);
        $pdo = new PDO($dsn, $user, $pass, [
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
            PDO::ATTR_EMULATE_PREPARES => false,
            PDO::ATTR_TIMEOUT => 5,
        ]);

        // Auto-bootstrap 2FA & support ticket tables if missing
        $pdo->exec("CREATE TABLE IF NOT EXISTS `user_2fa_codes` (
            `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
            `user_id` BIGINT UNSIGNED NULL DEFAULT NULL,
            `email` VARCHAR(190) NOT NULL,
            `code` CHAR(6) NOT NULL,
            `purpose` ENUM('login', 'register', 'support_autoreply') NOT NULL DEFAULT 'login',
            `is_used` TINYINT(1) NOT NULL DEFAULT 0,
            `expires_at` TIMESTAMP NOT NULL,
            `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
            PRIMARY KEY (`id`),
            KEY `idx_2fa_email_code` (`email`, `code`, `is_used`, `expires_at`),
            KEY `idx_2fa_user_id` (`user_id`)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;");

        $pdo->exec("CREATE TABLE IF NOT EXISTS `silent_browser_support_tickets` (
            `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
            `ticket_id` VARCHAR(32) NOT NULL,
            `source` ENUM('web_form', 'inbound_email') NOT NULL DEFAULT 'inbound_email',
            `webhook_event_id` VARCHAR(128) NULL DEFAULT NULL,
            `sender_email` VARCHAR(255) NOT NULL,
            `sender_name` VARCHAR(160) NULL DEFAULT NULL,
            `recipient_email` VARCHAR(255) NOT NULL DEFAULT 'support@silentbrowser.silentbot.online',
            `subject` VARCHAR(500) NOT NULL,
            `message_body` LONGTEXT NOT NULL,
            `original_message_id` VARCHAR(255) NULL DEFAULT NULL,
            `status` ENUM('open', 'replied', 'closed') NOT NULL DEFAULT 'open',
            `autoreply_sent` TINYINT(1) NOT NULL DEFAULT 0,
            `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
            PRIMARY KEY (`id`),
            UNIQUE KEY `uk_ticket_id` (`ticket_id`),
            KEY `idx_ticket_sender` (`sender_email`),
            KEY `idx_ticket_status` (`status`),
            KEY `idx_ticket_created_at` (`created_at`)
        ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;");

        // Idempotent column check for users.app_version, 2FA, and profile security settings columns
        try {
            $pdo->exec("ALTER TABLE `users`
                ADD COLUMN IF NOT EXISTS `app_version` VARCHAR(32) NOT NULL DEFAULT '0.0.8',
                ADD COLUMN IF NOT EXISTS `two_factor_enabled` TINYINT(1) NOT NULL DEFAULT 0,
                ADD COLUMN IF NOT EXISTS `two_factor_method` VARCHAR(32) NOT NULL DEFAULT 'email',
                ADD COLUMN IF NOT EXISTS `two_factor_updated_at` TIMESTAMP NULL DEFAULT NULL,
                ADD COLUMN IF NOT EXISTS `security_alerts` TINYINT(1) NOT NULL DEFAULT 1,
                ADD COLUMN IF NOT EXISTS `biometric_enabled` TINYINT(1) NOT NULL DEFAULT 1,
                ADD COLUMN IF NOT EXISTS `password_changed_at` TIMESTAMP NULL DEFAULT NULL,
                ADD COLUMN IF NOT EXISTS `theme_preference` VARCHAR(16) NOT NULL DEFAULT 'white',
                ADD COLUMN IF NOT EXISTS `theme_updated_at` BIGINT UNSIGNED NOT NULL DEFAULT 0,
                ADD COLUMN IF NOT EXISTS `news_feed_enabled` TINYINT(1) NOT NULL DEFAULT 0,
                ADD COLUMN IF NOT EXISTS `news_feed_updated_at` BIGINT UNSIGNED NOT NULL DEFAULT 0");
        } catch (Throwable) {}
    } catch (Throwable $e) {
        error_log('[SilentBrowser API] DB connection failed: ' . $e->getMessage());
        $pdo = null;
    }
    return $pdo;
}

/**
 * Pure PHP SSL/STARTTLS socket SMTP mail sender targeting Hostinger SMTP (port 465 or 587)
 */
function sb_send_smtp_mail(
    string $to,
    string $toName,
    string $subject,
    string $htmlBody,
    ?string $replyTo = null
): array {
    global $smtpHost, $smtpPort, $smtpUser, $smtpPass;

    if ($smtpHost === '' || $smtpUser === '' || $smtpPass === '') {
        error_log('[SilentBrowser API] Missing SMTP credentials in .env');
        return ['ok' => false, 'error' => 'SMTP credentials not configured in .env'];
    }

    $safeTo = str_replace(["\r", "\n", '<', '>'], '', trim($to));
    $safeToName = str_replace(["\r", "\n"], '', trim($toName));
    $safeSubject = str_replace(["\r", "\n"], '', trim($subject));
    $safeFromEmail = str_replace(["\r", "\n", '<', '>'], '', trim($smtpUser));

    if (!filter_var($safeTo, FILTER_VALIDATE_EMAIL)) {
        return ['ok' => false, 'error' => 'Invalid recipient address'];
    }

    $cleanHost = preg_replace('/^[a-z]+:\/\//i', '', $smtpHost);
    $socketTarget = ($smtpPort === 465 ? 'ssl://' : 'tcp://') . "{$cleanHost}:{$smtpPort}";
    $fromName = 'Silent Browser Security';

    $ctx = stream_context_create([
        'ssl' => [
            'verify_peer' => true,
            'verify_peer_name' => true,
            'allow_self_signed' => false,
        ],
    ]);

    $fp = @stream_socket_client($socketTarget, $errno, $errstr, 12, STREAM_CLIENT_CONNECT, $ctx);
    if (!$fp) {
        error_log("[SilentBrowser SMTP] Socket connect failed: {$errstr} ({$errno})");
        return ['ok' => false, 'error' => "SMTP socket connect failed: {$errstr} ({$errno})"];
    }
    stream_set_timeout($fp, 12);

    $read = static function () use ($fp): string {
        $data = '';
        while ($line = fgets($fp, 512)) {
            $data .= $line;
            if (isset($line[3]) && $line[3] === ' ') {
                break;
            }
        }
        return trim($data);
    };

    $send = static function (string $cmd) use ($fp, $read): string {
        fwrite($fp, $cmd . "\r\n");
        return $read();
    };

    $greeting = $read();
    if (!str_starts_with($greeting, '220')) {
        fclose($fp);
        return ['ok' => false, 'error' => "Unexpected SMTP greeting: {$greeting}"];
    }

    $send('EHLO browser.silentbot.online');
    if ($smtpPort === 587) {
        $tlsResp = $send('STARTTLS');
        if (!str_starts_with($tlsResp, '220')) {
            fclose($fp);
            return ['ok' => false, 'error' => 'STARTTLS rejected: ' . $tlsResp];
        }
        if (!@stream_socket_enable_crypto($fp, true, STREAM_CRYPTO_METHOD_TLSv1_2_CLIENT | STREAM_CRYPTO_METHOD_TLSv1_3_CLIENT)) {
            fclose($fp);
            return ['ok' => false, 'error' => 'TLS negotiation failed on port 587'];
        }
        $send('EHLO browser.silentbot.online');
    }

    $auth = $send('AUTH LOGIN');
    if (!str_starts_with($auth, '334')) {
        fclose($fp);
        return ['ok' => false, 'error' => "AUTH LOGIN rejected: {$auth}"];
    }

    $uResp = $send(base64_encode($safeFromEmail));
    if (!str_starts_with($uResp, '334')) {
        fclose($fp);
        return ['ok' => false, 'error' => "SMTP user rejected: {$uResp}"];
    }

    $pResp = $send(base64_encode($smtpPass));
    if (!str_starts_with($pResp, '235')) {
        fclose($fp);
        error_log('[SilentBrowser SMTP] Authentication failed: ' . $pResp);
        return ['ok' => false, 'error' => "SMTP authentication failed: {$pResp}"];
    }

    $mf = $send("MAIL FROM:<{$safeFromEmail}>");
    if (!str_starts_with($mf, '250')) {
        fclose($fp);
        return ['ok' => false, 'error' => "MAIL FROM rejected: {$mf}"];
    }

    $rcpt = $send("RCPT TO:<{$safeTo}>");
    if (!str_starts_with($rcpt, '250') && !str_starts_with($rcpt, '251')) {
        fclose($fp);
        return ['ok' => false, 'error' => "RCPT TO rejected: {$rcpt}"];
    }

    $dResp = $send('DATA');
    if (!str_starts_with($dResp, '354')) {
        fclose($fp);
        return ['ok' => false, 'error' => "DATA rejected: {$dResp}"];
    }

    $headers = [
        'From: =?UTF-8?B?' . base64_encode($fromName) . "?= <{$safeFromEmail}>",
        'To: =?UTF-8?B?' . base64_encode($safeToName) . "?= <{$safeTo}>",
        'Subject: =?UTF-8?B?' . base64_encode($safeSubject) . '?=',
        'Date: ' . date('r'),
        'MIME-Version: 1.0',
        'Content-Type: text/html; charset=UTF-8',
        'Content-Transfer-Encoding: base64',
        'X-Mailer: SilentBrowser-Mailer/2.4',
        'X-Priority: 1 (Highest)',
    ];
    if ($replyTo !== null && $replyTo !== '') {
        $safeReplyTo = str_replace(["\r", "\n", '<', '>'], '', trim($replyTo));
        if (filter_var($safeReplyTo, FILTER_VALIDATE_EMAIL)) {
            $headers[] = "Reply-To: <{$safeReplyTo}>";
        }
    }

    $payload = implode("\r\n", $headers) . "\r\n\r\n" . chunk_split(base64_encode($htmlBody)) . "\r\n.\r\n";
    fwrite($fp, $payload);
    $sendResp = $read();

    $send('QUIT');
    fclose($fp);

    if (!str_starts_with($sendResp, '250')) {
        return ['ok' => false, 'error' => "Message rejected: {$sendResp}"];
    }

    return ['ok' => true, 'response' => $sendResp];
}

function sb_email_template_base(string $title, string $innerHtml): string
{
    global $portalUrl;
    $portalDisplay = preg_replace('#^https?://#', '', rtrim($portalUrl, '/'));

    return <<<HTML
<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1.0" />
  <title>{$title}</title>
</head>
<body style="margin:0; padding:0; background-color:#0f172a; font-family:-apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, Helvetica, Arial, sans-serif; color:#e2e8f0;">
  <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="background-color:#0f172a; padding:32px 16px;">
    <tr>
      <td align="center">
        <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="max-width:640px; background-color:#1e293b; border-radius:16px; border:1px solid #334155; overflow:hidden; box-shadow:0 12px 36px rgba(0,0,0,0.45);">
          <tr>
            <td style="padding:28px 32px 20px 32px; background:linear-gradient(135deg, #08783A 0%, #064e26 100%); text-align:left;">
              <span style="display:inline-block; font-size:11px; font-weight:700; letter-spacing:1.5px; text-transform:uppercase; color:#bbf7d0; background:rgba(0,0,0,0.28); padding:4px 10px; border-radius:999px; margin-bottom:8px;">
                SILENT BROWSER SECURITY · PRODUCTION
              </span>
              <h1 style="margin:0; font-size:22px; font-weight:700; color:#ffffff; letter-spacing:-0.4px;">
                {$title}
              </h1>
            </td>
          </tr>
          <tr>
            <td style="padding:32px; font-size:15px; line-height:1.6; color:#e2e8f0;">
              {$innerHtml}
            </td>
          </tr>
          <tr>
            <td style="padding:24px 32px; background-color:#0f172a; border-top:1px solid #334155; text-align:center; font-size:12px; color:#94a3b8; line-height:1.5;">
              <p style="margin:0 0 6px 0; font-weight:600; color:#cbd5e1;">Silent Browser · Published by Silent Bot LLC</p>
              <p style="margin:0 0 8px 0;">Portal: <a href="{$portalUrl}" style="color:#10b981; text-decoration:none;">{$portalDisplay}</a> | Support: <a href="mailto:support@silentbrowser.silentbot.online" style="color:#10b981; text-decoration:none;">support@silentbrowser.silentbot.online</a> | +1 (530) 481-6886</p>
              <p style="margin:0; font-size:11px; color:#64748b;">Zero-Telemetry Guarantee · DNT: 1 &amp; Sec-GPC: 1 · AES-256-GCM Local Keystore</p>
            </td>
          </tr>
        </table>
      </td>
    </tr>
  </table>
</body>
</html>
HTML;
}

function sb_email_welcome_with_terms(string $email, string $code): string
{
    global $portalUrl;
    $safeEmail = htmlspecialchars($email, ENT_QUOTES, 'UTF-8');
    $title = 'Welcome, Terms Accepted & Account 2FA Code';
    $innerHtml = <<<HTML
<p style="margin-top:0;">Hello (<code>{$safeEmail}</code>),</p>
<p>Welcome to <strong>Silent Browser</strong> by <strong>Silent Bot LLC</strong>! Your account creation request succeeded with your explicit confirmation of our <strong>Terms &amp; Conditions</strong> and <strong>Zero-Telemetry Privacy Policy</strong>.</p>

<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="margin:24px 0; background-color:#0f172a; border:2px solid #08783A; border-radius:12px; text-align:center;">
  <tr>
    <td style="padding:24px 16px;">
      <div style="font-size:12px; font-weight:700; letter-spacing:1.5px; text-transform:uppercase; color:#10b981; margin-bottom:8px;">
        YOUR 6-DIGIT ACCOUNT AUTHORIZATION CODE
      </div>
      <div style="font-family:'Courier New', Courier, monospace; font-size:36px; font-weight:800; letter-spacing:8px; color:#ffffff; background:#1e293b; display:inline-block; padding:10px 24px; border-radius:8px; border:1px solid #334155;">
        {$code}
      </div>
      <div style="font-size:12px; color:#94a3b8; margin-top:10px;">
        Valid for <strong>15 minutes</strong>. Enter this code to finalize your 2FA-verified account session.
      </div>
    </td>
  </tr>
</table>

<h3 style="margin:24px 0 10px 0; font-size:16px; color:#ffffff; border-bottom:1px solid #334155; padding-bottom:6px;">Latest Security Improvements &amp; Application Updates</h3>
<table role="presentation" width="100%" cellpadding="10" cellspacing="0" border="0" style="background:#0f172a; border-radius:8px; font-size:13px; margin-bottom:20px; border:1px solid #334155;">
  <tr style="border-bottom:1px solid #334155;">
    <td style="color:#10b981; font-weight:700; width:175px;">Android Mobile v16.0</td>
    <td>Build 16 native Jetpack Compose client with biometric lock, Global Rotate, ad-blocker engine &amp; proximity panic wipe.</td>
  </tr>
  <tr style="border-bottom:1px solid #334155;">
    <td style="color:#10b981; font-weight:700;">Windows Desktop v0.0.8</td>
    <td>EasyList/EasyPrivacy shield, SHA-256 download quarantine, auto-lock vault &amp; AES-256-GCM export.</td>
  </tr>
  <tr style="border-bottom:1px solid #334155;">
    <td style="color:#10b981; font-weight:700;">2FA Email Protection</td>
    <td>Mandatory 6-digit Hostinger TLS/SSL SMTP code verification &amp; self-service profile 2FA toggle.</td>
  </tr>
  <tr>
    <td style="color:#10b981; font-weight:700;">Terms Consent Status</td>
    <td><strong>ACCEPTED</strong> — Recorded with zero-telemetry local-first storage conflict resolution.</td>
  </tr>
</table>

<p style="margin:0 0 16px 0; text-align:center;">
  <a href="{$portalUrl}#sync-portal" style="display:inline-block; background:#08783A; color:#ffffff; text-decoration:none; font-weight:700; padding:12px 24px; border-radius:8px; font-size:14px;">Open Silent Browser Portal &amp; Verify Code</a>
</p>

<p style="margin:0; font-size:13px; color:#94a3b8;">Need assistance? Reply directly to this email or contact <a href="mailto:support@silentbrowser.silentbot.online" style="color:#10b981;">support@silentbrowser.silentbot.online</a>.</p>
HTML;

    return sb_email_template_base($title, $innerHtml);
}

function sb_email_2fa_login(string $email, string $code, string $ip, string $ua): string
{
    $title = 'Password Sign-In 2FA Authorization Code';
    $timeUtc = gmdate('Y-m-d H:i:s') . ' UTC';
    $safeEmail = htmlspecialchars($email, ENT_QUOTES, 'UTF-8');
    $safeIp = htmlspecialchars($ip, ENT_QUOTES, 'UTF-8');
    $safeUa = htmlspecialchars(substr($ua, 0, 120), ENT_QUOTES, 'UTF-8');

    $innerHtml = <<<HTML
<p style="margin-top:0;">Hello,</p>
<p>A password sign-in attempt was verified for your <strong>Silent Browser</strong> account (<code>{$safeEmail}</code>). Enter the 2FA code below to authorize this session.</p>

<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="margin:24px 0; background-color:#0f172a; border:2px solid #08783A; border-radius:12px; text-align:center;">
  <tr>
    <td style="padding:24px 16px;">
      <div style="font-size:12px; font-weight:700; letter-spacing:1.5px; text-transform:uppercase; color:#10b981; margin-bottom:8px;">
        SECURITY 2FA AUTHORIZATION CODE
      </div>
      <div style="font-family:'Courier New', Courier, monospace; font-size:36px; font-weight:800; letter-spacing:8px; color:#ffffff; background:#1e293b; display:inline-block; padding:10px 24px; border-radius:8px; border:1px solid #334155;">
        {$code}
      </div>
      <div style="font-size:12px; color:#94a3b8; margin-top:10px;">
        Expires in <strong>15 minutes</strong>. Never share this code with anyone.
      </div>
    </td>
  </tr>
</table>

<h3 style="margin:20px 0 10px 0; font-size:15px; color:#ffffff; border-bottom:1px solid #334155; padding-bottom:6px;">Sign-In Telemetry Summary</h3>
<table role="presentation" width="100%" cellpadding="8" cellspacing="0" border="0" style="background:#0f172a; border-radius:8px; font-size:13px; margin-bottom:20px; border:1px solid #334155;">
  <tr style="border-bottom:1px solid #334155;"><td style="color:#94a3b8; width:140px;">Timestamp:</td><td style="color:#ffffff; font-family:monospace;">{$timeUtc}</td></tr>
  <tr style="border-bottom:1px solid #334155;"><td style="color:#94a3b8;">Observed IP:</td><td style="color:#ffffff; font-family:monospace;">{$safeIp}</td></tr>
  <tr><td style="color:#94a3b8;">Client Agent:</td><td style="color:#cbd5e1; font-size:12px;">{$safeUa}</td></tr>
</table>

<p style="margin:0; font-size:13px; color:#f87171;">
  <strong>Did not attempt to sign in?</strong> Do not share this code and update your password immediately.
</p>
HTML;

    return sb_email_template_base($title, $innerHtml);
}

function sb_email_login_verified(string $email, string $ip): string
{
    $title = 'Session Authorized & Active';
    $timeUtc = gmdate('Y-m-d H:i:s') . ' UTC';
    $safeEmail = htmlspecialchars($email, ENT_QUOTES, 'UTF-8');
    $safeIp = htmlspecialchars($ip, ENT_QUOTES, 'UTF-8');

    $innerHtml = <<<HTML
<p style="margin-top:0;">Hello,</p>
<p>Your Silent Browser account (<code>{$safeEmail}</code>) has completed <strong>Two-Factor Authentication (2FA)</strong> and is now authorized for cross-device bookmark &amp; settings synchronization.</p>
<table role="presentation" width="100%" cellpadding="8" cellspacing="0" border="0" style="background:#0f172a; border-radius:8px; font-size:13px; margin:18px 0; border:1px solid #334155;">
  <tr style="border-bottom:1px solid #334155;"><td style="color:#94a3b8; width:140px;">Verified At:</td><td style="color:#ffffff; font-family:monospace;">{$timeUtc}</td></tr>
  <tr><td style="color:#94a3b8;">Authorized IP:</td><td style="color:#ffffff; font-family:monospace;">{$safeIp}</td></tr>
</table>
<p style="margin:0; font-size:13px; color:#94a3b8;">You may sign out or manage 2FA settings anytime from the Account Sync Portal.</p>
HTML;

    return sb_email_template_base($title, $innerHtml);
}

function sb_email_support_autoreply(string $name, string $subject, string $userMessage, string $ticketId): string
{
    global $portalUrl;
    $title = "Auto-Reply: Ticket #{$ticketId} Received";
    $safeName = htmlspecialchars($name, ENT_QUOTES, 'UTF-8');
    $safeSub = htmlspecialchars($subject, ENT_QUOTES, 'UTF-8');
    $safeMsg = nl2br(htmlspecialchars($userMessage, ENT_QUOTES, 'UTF-8'));

    $innerHtml = <<<HTML
<p style="margin-top:0;">Hello {$safeName},</p>
<p>Thank you for contacting <strong>Silent Bot LLC</strong> Support! This automated reply confirms that your inquiry has been logged as <strong>Ticket #{$ticketId}</strong> and routed to our engineering team.</p>

<div style="background-color:#0f172a; border-left:4px solid #08783A; padding:14px 18px; border-radius:0 8px 8px 0; margin:18px 0; font-size:13px;">
  <strong style="display:block; color:#10b981; margin-bottom:4px;">Subject: {$safeSub}</strong>
  <div style="color:#cbd5e1;">{$safeMsg}</div>
</div>

<table role="presentation" width="100%" cellpadding="8" cellspacing="0" border="0" style="background:#0f172a; border-radius:8px; font-size:13px; margin-bottom:20px; border:1px solid #334155;">
  <tr style="border-bottom:1px solid #334155;"><td style="color:#10b981; font-weight:700;">Ticket Reference</td><td style="font-family:monospace;">#{$ticketId}</td></tr>
  <tr style="border-bottom:1px solid #334155;"><td style="color:#10b981; font-weight:700;">Submission Source</td><td>Web Contact Portal</td></tr>
  <tr style="border-bottom:1px solid #334155;"><td style="color:#10b981; font-weight:700;">Response SLA</td><td>Within 24 business hours</td></tr>
  <tr style="border-bottom:1px solid #334155;"><td style="color:#10b981; font-weight:700;">Latest Releases</td><td>Android v16.0 (Build 16) &amp; Windows x64/ia32 v0.0.8</td></tr>
  <tr><td style="color:#10b981; font-weight:700;">Portal &amp; Docs</td><td><a href="{$portalUrl}" style="color:#10b981;">{$portalUrl}</a></td></tr>
</table>

<p style="margin:0; font-size:12px; color:#94a3b8;">Silent Bot LLC · support@silentbrowser.silentbot.online · +1 (530) 481-6886</p>
HTML;

    return sb_email_template_base($title, $innerHtml);
}

function sb_email_password_changed(string $email, string $displayName, string $ip, string $ua, int $revokedOthers): string
{
    global $portalUrl;
    $title = 'Account Password Updated';
    $timeUtc = gmdate('Y-m-d H:i:s') . ' UTC';
    $safeName = htmlspecialchars($displayName !== '' ? $displayName : $email, ENT_QUOTES, 'UTF-8');
    $safeEmail = htmlspecialchars($email, ENT_QUOTES, 'UTF-8');
    $safeIp = htmlspecialchars($ip, ENT_QUOTES, 'UTF-8');
    $safeUa = htmlspecialchars(substr($ua, 0, 120), ENT_QUOTES, 'UTF-8');
    $revokedNote = $revokedOthers > 0
        ? "{$revokedOthers} other active session(s) signed out automatically."
        : 'Current device session kept active.';

    $innerHtml = <<<HTML
<p style="margin-top:0;">Hello {$safeName},</p>
<p>This security confirmation verifies that the password for your <strong>Silent Browser</strong> account (<code>{$safeEmail}</code>) was updated.</p>
<table role="presentation" width="100%" cellpadding="8" cellspacing="0" border="0" style="background:#0f172a; border-radius:8px; font-size:13px; margin:18px 0; border:1px solid #334155;">
  <tr style="border-bottom:1px solid #334155;"><td style="color:#94a3b8; width:150px;">Updated At:</td><td style="color:#ffffff; font-family:monospace;">{$timeUtc}</td></tr>
  <tr style="border-bottom:1px solid #334155;"><td style="color:#94a3b8;">Client IP:</td><td style="color:#ffffff; font-family:monospace;">{$safeIp}</td></tr>
  <tr style="border-bottom:1px solid #334155;"><td style="color:#94a3b8;">Session Action:</td><td style="color:#10b981; font-weight:700;">{$revokedNote}</td></tr>
  <tr><td style="color:#94a3b8;">Client Agent:</td><td style="color:#cbd5e1; font-size:12px;">{$safeUa}</td></tr>
</table>
<p style="margin:0 0 14px 0; font-size:13px; color:#f87171;">
  <strong>Did not authorize this change?</strong> Contact <a href="mailto:support@silentbrowser.silentbot.online" style="color:#10b981;">support@silentbrowser.silentbot.online</a> immediately or manage your active sessions from <a href="{$portalUrl}#sync-portal" style="color:#10b981;">the Silent Sync Portal</a>.
</p>
HTML;

    return sb_email_template_base($title, $innerHtml);
}

function sb_client_ip(): string
{
    foreach (['HTTP_CF_CONNECTING_IP', 'HTTP_X_REAL_IP', 'HTTP_X_FORWARDED_FOR', 'REMOTE_ADDR'] as $header) {
        $val = $_SERVER[$header] ?? '';
        if ($val !== '') {
            $first = trim(explode(',', $val)[0]);
            if (filter_var($first, FILTER_VALIDATE_IP)) {
                return $first;
            }
        }
    }
    return '0.0.0.0';
}

function sb_detect_client_platform(array $body = []): string
{
    $explicit = strtolower(trim((string)($body['platform'] ?? '')));
    if (in_array($explicit, ['android', 'desktop', 'web'], true)) {
        return $explicit;
    }
    $clientHeader = strtolower((string)($_SERVER['HTTP_X_SILENT_CLIENT'] ?? $_SERVER['HTTP_USER_AGENT'] ?? ''));
    if (str_contains($clientHeader, 'android')) {
        return 'android';
    }
    if (str_contains($clientHeader, 'electron') || str_contains($clientHeader, 'desktop') || str_contains($clientHeader, 'silentbrowser-desktop')) {
        return 'desktop';
    }
    return 'web';
}

function sb_normalize_account_theme(?string $raw, string $fallback = 'white'): string
{
    $norm = strtolower(trim((string)$raw));
    if ($norm === 'white' || $norm === 'light') {
        return 'white';
    }
    if ($norm === 'black' || $norm === 'dark') {
        return 'black';
    }
    if ($norm === 'midnight' || $norm === 'cyber') {
        return 'midnight';
    }
    if (in_array($norm, ALLOWED_THEMES, true)) {
        return $norm;
    }
    return $fallback;
}

function sb_default_browser_settings(): array
{
    return [
        'theme' => 'white',
        'theme_updated_at' => 0,
        'news_feed_enabled' => false,
        'news_feed_updated_at' => 0,
        'news_prompt_dismissed' => false,
        'news_feed_refresh_minutes' => 5,
        'show_home_panic_wipe' => false,
        'show_home_history' => false,
        'startup_behavior' => 'home',
        'search_engine_id' => 'silent',
        'engine_mode' => 'MULTI_ENGINE',
        'adblock_enabled' => true,
        'dnt_enabled' => true,
        'gpc_enabled' => true,
        'fingerprint_shield' => true,
        'https_everywhere' => true,
        'javascript_enabled' => true,
        'block_third_party_cookies' => true,
        'anti_scam_enabled' => true,
        'shielded_ip_enabled' => true,
        'active_relay_location' => 'Zurich, Switzerland',
        'clean_stealth_mode' => true,
        'suggestions_enabled' => true,
        'always_incognito' => false,
        'auto_purge_tab_closure' => true,
        'autofill_enabled' => true,
        'biometric_enabled' => true,
        'proximity_panic_enabled' => true,
        'webrtc_leak_guard' => true,
        'identity_profile' => 'default_android',
        'selected_user_agent' => 'Default Android',
        'block_popups_enabled' => true,
        'proxy_mode' => 'direct',
        'proxy_host' => '',
        'proxy_port' => 0,
        'proxy_bypass' => '',
    ];
}

function sb_fetch_user_settings(?PDO $pdo, int $userId): array
{
    $defaults = sb_default_browser_settings();
    if (!$pdo instanceof PDO) {
        return $defaults;
    }
    try {
        $uStmt = $pdo->prepare('SELECT theme_preference, theme_updated_at, news_feed_enabled, news_feed_updated_at FROM users WHERE id = ? LIMIT 1');
        $uStmt->execute([$userId]);
        $userRow = $uStmt->fetch() ?: [];
        $accountThemeRaw = (string)($userRow['theme_preference'] ?? '');
        $accountThemeTs = (int)($userRow['theme_updated_at'] ?? 0);
        $accountTheme = $accountThemeRaw !== ''
            ? sb_normalize_account_theme($accountThemeRaw, $defaults['theme'])
            : $defaults['theme'];
        $accountNewsEnabled = !empty($userRow['news_feed_enabled']);
        $accountNewsTs = (int)($userRow['news_feed_updated_at'] ?? 0);

        $sStmt = $pdo->prepare(
            'SELECT theme_mode, search_engine, adblock_enabled, dnt_enabled, gpc_enabled, proxy_mode, proxy_host, proxy_port, proxy_bypass, settings_json, version, updated_at
             FROM browser_settings WHERE user_id = ? LIMIT 1'
        );
        $sStmt->execute([$userId]);
        $row = $sStmt->fetch();
        if (!$row) {
            return array_merge($defaults, [
                'theme' => $accountTheme,
                'theme_updated_at' => $accountThemeTs,
                'news_feed_enabled' => $accountNewsEnabled,
                'news_feed_updated_at' => $accountNewsTs,
            ]);
        }
        $merged = array_merge($defaults, [
            'theme' => sb_normalize_account_theme((string)($row['theme_mode'] ?: $accountTheme), $accountTheme),
            'theme_updated_at' => $accountThemeTs,
            'news_feed_enabled' => $accountNewsEnabled,
            'news_feed_updated_at' => $accountNewsTs,
            'search_engine_id' => (string)($row['search_engine'] ?: $defaults['search_engine_id']),
            'adblock_enabled' => (bool)$row['adblock_enabled'],
            'dnt_enabled' => (bool)$row['dnt_enabled'],
            'gpc_enabled' => (bool)$row['gpc_enabled'],
            'proxy_mode' => (string)($row['proxy_mode'] ?: 'direct'),
            'proxy_host' => (string)($row['proxy_host'] ?? ''),
            'proxy_port' => (int)($row['proxy_port'] ?? 0),
            'proxy_bypass' => (string)($row['proxy_bypass'] ?? ''),
            'settings_version' => (int)($row['version'] ?? 1),
            'updated_at' => $row['updated_at'],
        ]);
        if (!empty($row['settings_json'])) {
            $decoded = json_decode((string)$row['settings_json'], true);
            if (is_array($decoded)) {
                $merged = array_merge($merged, $decoded, [
                    'settings_version' => (int)($row['version'] ?? 1),
                    'updated_at' => $row['updated_at'],
                ]);
            }
        }
        $jsonThemeTs = (int)($merged['theme_updated_at'] ?? 0);
        if ($accountThemeTs >= $jsonThemeTs && $accountThemeRaw !== '') {
            $merged['theme'] = $accountTheme;
            $merged['theme_updated_at'] = $accountThemeTs;
        } else {
            $merged['theme'] = sb_normalize_account_theme((string)($merged['theme'] ?? $accountTheme), $accountTheme);
            $merged['theme_updated_at'] = max($accountThemeTs, $jsonThemeTs);
        }

        $jsonNewsTs = (int)($merged['news_feed_updated_at'] ?? 0);
        if ($accountNewsTs >= $jsonNewsTs) {
            $merged['news_feed_enabled'] = $accountNewsEnabled;
            $merged['news_feed_updated_at'] = $accountNewsTs;
        } else {
            $merged['news_feed_enabled'] = !empty($merged['news_feed_enabled']);
            $merged['news_feed_updated_at'] = max($accountNewsTs, $jsonNewsTs);
        }
        $allowedRefresh = [0, 5, 15, 30, 60];
        $refreshMins = (int)($merged['news_feed_refresh_minutes'] ?? 5);
        $merged['news_feed_refresh_minutes'] = in_array($refreshMins, $allowedRefresh, true) ? $refreshMins : 5;
        $merged['news_prompt_dismissed'] = !empty($merged['news_prompt_dismissed']);
        $startup = strtolower(trim((string)($merged['startup_behavior'] ?? 'home')));
        $merged['startup_behavior'] = in_array($startup, ['home', 'restore_home', 'incognito'], true) ? $startup : 'home';

        return $merged;
    } catch (Throwable) {
        return $defaults;
    }
}

function sb_save_user_settings_with_meta(PDO $pdo, int $userId, array $incoming): array
{
    $existing = sb_fetch_user_settings($pdo, $userId);
    $allowedEngines = ['silent', 'duckduckgo', 'brave', 'startpage', 'ecosia', 'mojeek', 'google', 'bing', 'yahoo'];
    $allowedProxyModes = ['direct', 'system', 'http', 'https', 'socks5'];

    $uStmt = $pdo->prepare('SELECT theme_preference, theme_updated_at, news_feed_enabled, news_feed_updated_at FROM users WHERE id = ? LIMIT 1');
    $uStmt->execute([$userId]);
    $uRow = $uStmt->fetch() ?: [];
    $serverTheme = sb_normalize_account_theme((string)($uRow['theme_preference'] ?? $existing['theme'] ?? 'white'), 'white');
    $serverThemeTs = (int)($uRow['theme_updated_at'] ?? $existing['theme_updated_at'] ?? 0);
    $serverNewsEnabled = isset($uRow['news_feed_enabled']) ? !empty($uRow['news_feed_enabled']) : !empty($existing['news_feed_enabled']);
    $serverNewsTs = (int)($uRow['news_feed_updated_at'] ?? $existing['news_feed_updated_at'] ?? 0);

    $merged = $existing;
    $themeResolution = 'server_authoritative';
    $effectiveTheme = $serverTheme;
    $effectiveThemeTs = $serverThemeTs;

    $hasThemePatch = array_key_exists('theme', $incoming) || array_key_exists('theme_mode', $incoming);
    if ($hasThemePatch) {
        $rawTheme = strtolower(trim((string)($incoming['theme'] ?? $incoming['theme_mode'] ?? '')));
        if ($rawTheme !== '') {
            $candidateTheme = sb_normalize_account_theme($rawTheme, $serverTheme);
            $incomingTs = (int)($incoming['theme_updated_at'] ?? $incoming['client_timestamp'] ?? 0);
            $resolvedIncomingTs = $incomingTs > 0 ? $incomingTs : (int)round(microtime(true) * 1000);

            if ($resolvedIncomingTs >= $serverThemeTs) {
                $effectiveTheme = $candidateTheme;
                $effectiveThemeTs = $resolvedIncomingTs;
                $themeResolution = 'client_applied';
                if (in_array($rawTheme, ['stealth_green', 'cyber_purple'], true)) {
                    $merged['theme_preset'] = $rawTheme;
                } else {
                    $merged['theme_preset'] = $candidateTheme;
                }
                $pdo->prepare('UPDATE users SET theme_preference = :theme, theme_updated_at = :updated_at WHERE id = :id')
                    ->execute([
                        ':theme' => $effectiveTheme,
                        ':updated_at' => $effectiveThemeTs,
                        ':id' => $userId,
                    ]);
            } else {
                $effectiveTheme = $serverTheme;
                $effectiveThemeTs = $serverThemeTs;
                $themeResolution = 'remote_newer';
            }
        }
    }

    $merged['theme'] = $effectiveTheme;
    $merged['theme_updated_at'] = $effectiveThemeTs;

    $newsResolution = 'server_authoritative';
    $effectiveNewsEnabled = $serverNewsEnabled;
    $effectiveNewsTs = $serverNewsTs;

    if (array_key_exists('news_feed_enabled', $incoming)) {
        $candidateNews = filter_var($incoming['news_feed_enabled'], FILTER_VALIDATE_BOOLEAN, FILTER_NULL_ON_FAILURE)
            ?? !empty($incoming['news_feed_enabled']);
        $incomingNewsTs = (int)($incoming['news_feed_updated_at'] ?? $incoming['client_timestamp'] ?? 0);
        $resolvedIncomingNewsTs = $incomingNewsTs > 0 ? $incomingNewsTs : (int)round(microtime(true) * 1000);

        if ($resolvedIncomingNewsTs >= $serverNewsTs) {
            $effectiveNewsEnabled = $candidateNews;
            $effectiveNewsTs = $resolvedIncomingNewsTs;
            $newsResolution = 'client_applied';
            $pdo->prepare('UPDATE users SET news_feed_enabled = :enabled, news_feed_updated_at = :updated_at WHERE id = :id')
                ->execute([
                    ':enabled' => $effectiveNewsEnabled ? 1 : 0,
                    ':updated_at' => $effectiveNewsTs,
                    ':id' => $userId,
                ]);
        } else {
            $effectiveNewsEnabled = $serverNewsEnabled;
            $effectiveNewsTs = $serverNewsTs;
            $newsResolution = 'remote_newer';
        }
    }

    $merged['news_feed_enabled'] = $effectiveNewsEnabled;
    $merged['news_feed_updated_at'] = $effectiveNewsTs;
    if (array_key_exists('news_prompt_dismissed', $incoming)) {
        $merged['news_prompt_dismissed'] = filter_var($incoming['news_prompt_dismissed'], FILTER_VALIDATE_BOOLEAN, FILTER_NULL_ON_FAILURE)
            ?? !empty($incoming['news_prompt_dismissed']);
    }
    if (array_key_exists('news_feed_refresh_minutes', $incoming)) {
        $refreshMins = (int)$incoming['news_feed_refresh_minutes'];
        $merged['news_feed_refresh_minutes'] = in_array($refreshMins, [0, 5, 15, 30, 60], true) ? $refreshMins : 5;
    }
    if (array_key_exists('startup_behavior', $incoming)) {
        $startup = strtolower(trim((string)$incoming['startup_behavior']));
        $merged['startup_behavior'] = in_array($startup, ['home', 'restore_home', 'incognito'], true) ? $startup : 'home';
    }

    $rawEngine = strtolower(trim((string)($incoming['search_engine_id'] ?? $incoming['search_engine'] ?? $existing['search_engine_id'])));
    if ($rawEngine === 'silent_multi' || $rawEngine === 'silent_stealth') {
        $rawEngine = 'silent';
    }
    if ($rawEngine !== '') {
        $merged['search_engine_id'] = in_array($rawEngine, $allowedEngines, true) ? $rawEngine : substr($rawEngine, 0, 32);
    }

    $boolKeys = [
        'adblock_enabled',
        'dnt_enabled',
        'gpc_enabled',
        'fingerprint_shield',
        'https_everywhere',
        'javascript_enabled',
        'block_third_party_cookies',
        'anti_scam_enabled',
        'shielded_ip_enabled',
        'clean_stealth_mode',
        'suggestions_enabled',
        'always_incognito',
        'auto_purge_tab_closure',
        'autofill_enabled',
        'biometric_enabled',
        'proximity_panic_enabled',
        'webrtc_leak_guard',
        'block_popups_enabled',
        'show_home_panic_wipe',
        'show_home_history',
    ];
    foreach ($boolKeys as $bk) {
        if (array_key_exists($bk, $incoming)) {
            $merged[$bk] = filter_var($incoming[$bk], FILTER_VALIDATE_BOOLEAN, FILTER_NULL_ON_FAILURE) ?? !empty($incoming[$bk]);
        }
    }

    foreach (['engine_mode' => 40, 'active_relay_location' => 80, 'selected_user_agent' => 120, 'identity_profile' => 40] as $sk => $maxLen) {
        if (isset($incoming[$sk]) && is_scalar($incoming[$sk])) {
            $merged[$sk] = substr(trim((string)$incoming[$sk]), 0, $maxLen);
        }
    }

    if (isset($incoming['proxy_mode'])) {
        $pm = strtolower(trim((string)$incoming['proxy_mode']));
        $merged['proxy_mode'] = in_array($pm, $allowedProxyModes, true) ? $pm : 'direct';
    }
    if (array_key_exists('proxy_host', $incoming)) {
        $merged['proxy_host'] = substr(trim((string)$incoming['proxy_host']), 0, 255);
    }
    if (array_key_exists('proxy_port', $incoming)) {
        $merged['proxy_port'] = max(0, min(65535, (int)$incoming['proxy_port']));
    }
    if (array_key_exists('proxy_bypass', $incoming)) {
        $merged['proxy_bypass'] = substr(trim((string)$incoming['proxy_bypass']), 0, 1000);
    }
    if (isset($incoming['client_timestamp'])) {
        $merged['client_timestamp'] = (int)$incoming['client_timestamp'];
    }

    unset($merged['settings_version'], $merged['updated_at']);
    $json = json_encode($merged, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);

    $setStmt = $pdo->prepare(
        'INSERT INTO browser_settings (user_id, theme_mode, search_engine, adblock_enabled, dnt_enabled, gpc_enabled, proxy_mode, proxy_host, proxy_port, proxy_bypass, settings_json, version)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1)
         ON DUPLICATE KEY UPDATE
           theme_mode = VALUES(theme_mode),
           search_engine = VALUES(search_engine),
           adblock_enabled = VALUES(adblock_enabled),
           dnt_enabled = VALUES(dnt_enabled),
           gpc_enabled = VALUES(gpc_enabled),
           proxy_mode = VALUES(proxy_mode),
           proxy_host = VALUES(proxy_host),
           proxy_port = VALUES(proxy_port),
           proxy_bypass = VALUES(proxy_bypass),
           settings_json = VALUES(settings_json),
           version = version + 1'
    );
    $setStmt->execute([
        $userId,
        substr((string)$effectiveTheme, 0, 32),
        substr((string)$merged['search_engine_id'], 0, 32),
        !empty($merged['adblock_enabled']) ? 1 : 0,
        !empty($merged['dnt_enabled']) ? 1 : 0,
        !empty($merged['gpc_enabled']) ? 1 : 0,
        (string)$merged['proxy_mode'],
        (string)$merged['proxy_host'],
        (int)$merged['proxy_port'],
        (string)$merged['proxy_bypass'],
        $json,
    ]);

    if (array_key_exists('biometric_enabled', $incoming)) {
        try {
            $pdo->prepare('UPDATE users SET biometric_enabled = ? WHERE id = ?')
                ->execute([!empty($merged['biometric_enabled']) ? 1 : 0, $userId]);
        } catch (Throwable) {}
    }

    $fresh = sb_fetch_user_settings($pdo, $userId);
    return [
        'settings' => $fresh,
        'theme' => (string)($fresh['theme'] ?? $effectiveTheme),
        'theme_updated_at' => (int)($fresh['theme_updated_at'] ?? $effectiveThemeTs),
        'resolution' => $themeResolution,
        'news_feed_enabled' => !empty($fresh['news_feed_enabled']),
        'news_feed_updated_at' => (int)($fresh['news_feed_updated_at'] ?? $effectiveNewsTs),
        'news_resolution' => $newsResolution,
    ];
}

function sb_save_user_settings(PDO $pdo, int $userId, array $incoming): array
{
    $res = sb_save_user_settings_with_meta($pdo, $userId, $incoming);
    return $res['settings'];
}

function sb_get_auth_user(?PDO $pdo): ?array
{
    if (!$pdo instanceof PDO) {
        return null;
    }
    $authHeader = sb_get_authorization_header();
    if (!preg_match('/^Bearer\s+([A-Za-z0-9\-._~+\/]+=*)$/', $authHeader, $m)) {
        return null;
    }
    $token = trim($m[1]);
    if ($token === '') {
        return null;
    }
    $tokenHash = hash('sha256', $token);

    try {
        $stmt = $pdo->prepare(
            'SELECT s.id AS session_id, s.user_id, s.expires_at,
                    u.public_uid, u.email, u.display_name, u.status,
                    u.two_factor_enabled, u.two_factor_method, u.app_version,
                    u.security_alerts, u.biometric_enabled,
                    u.created_at, u.last_login_at, u.password_changed_at,
                    u.theme_preference, u.theme_updated_at
             FROM user_sessions s
             INNER JOIN users u ON u.id = s.user_id
             WHERE s.token_hash = ? AND s.expires_at > NOW() AND u.status = "active"
             LIMIT 1'
        );
        $stmt->execute([$tokenHash]);
        $row = $stmt->fetch();
        if ($row) {
            $upd = $pdo->prepare('UPDATE user_sessions SET last_used_at = NOW() WHERE id = ?');
            $upd->execute([$row['session_id']]);
            return $row;
        }
    } catch (Throwable $e) {
        error_log('[SilentBrowser API] Auth lookup failed: ' . $e->getMessage());
    }
    return null;
}

function sb_http_get_json(string $url, int $timeoutSec = 7): ?array
{
    if (!function_exists('curl_init')) {
        $ctx = stream_context_create([
            'http' => [
                'method' => 'GET',
                'timeout' => $timeoutSec,
                'header' => "User-Agent: SilentBrowser-FeedBot/1.2 (+https://browser.silentbot.online)\r\nAccept: application/json\r\n",
            ],
        ]);
        $raw = @file_get_contents($url, false, $ctx);
        if (!is_string($raw) || $raw === '') {
            return null;
        }
        $decoded = json_decode($raw, true);
        return is_array($decoded) ? $decoded : null;
    }

    $ch = curl_init($url);
    curl_setopt_array($ch, [
        CURLOPT_RETURNTRANSFER => true,
        CURLOPT_FOLLOWLOCATION => true,
        CURLOPT_MAXREDIRS => 3,
        CURLOPT_CONNECTTIMEOUT => 4,
        CURLOPT_TIMEOUT => $timeoutSec,
        CURLOPT_USERAGENT => 'SilentBrowser-FeedBot/1.2 (+https://browser.silentbot.online)',
        CURLOPT_HTTPHEADER => ['Accept: application/json'],
    ]);
    $raw = curl_exec($ch);
    $code = (int)curl_getinfo($ch, CURLINFO_HTTP_CODE);
    curl_close($ch);

    if (!is_string($raw) || $raw === '' || $code < 200 || $code >= 300) {
        return null;
    }
    $decoded = json_decode($raw, true);
    return is_array($decoded) ? $decoded : null;
}

function sb_dedupe_by_url(array $items, int $maxItems = 150): array
{
    $seen = [];
    $unique = [];
    foreach ($items as $item) {
        if (!is_array($item) || empty($item['url']) || empty($item['title'])) {
            continue;
        }
        $key = strtolower(rtrim((string)$item['url'], '/'));
        if ($key === '' || isset($seen[$key])) {
            continue;
        }
        $seen[$key] = true;
        $unique[] = $item;
        if (count($unique) >= $maxItems) {
            break;
        }
    }
    return $unique;
}

function sb_curated_tech_news_pool(): array
{
    $now = gmdate('c');
    $entries = [
        ['DEV Engineering', 'Rust in Production: Memory-Safe Network Proxies at Scale', 'Zero-copy packet routing and async runtime patterns for low-latency encrypted tunnels.', 'https://www.rust-lang.org/what/networking', 'RUST', '310 reactions'],
        ['Web Standards', 'Global Privacy Control (GPC) Specification & Browser Enforcement', 'How Sec-GPC: 1 headers communicate automated opt-out signals across modern web origins.', 'https://globalprivacycontrol.org/', 'GPC', '284 reactions'],
        ['Chromium Security', 'Site Isolation & Process Sandboxing Architecture', 'Isolating renderer processes per origin to mitigate speculative execution and memory leaks.', 'https://www.chromium.org/Home/chromium-security/site-isolation/', 'SECURITY', '265 reactions'],
        ['Mozilla Hacks', 'Total Cookie Protection & State Partitioning Deep Dive', 'Partitioning third-party storage jars per top-level site to defeat cross-site tracking.', 'https://blog.mozilla.org/en/mozilla/firefox-rolls-out-total-cookie-protection-by-default/', 'PRIVACY', '242 reactions'],
        ['Android Developers', 'Hardware-Backed BiometricPrompt & Keystore Cryptography', 'Binding AES-256-GCM vault keys directly to StrongBox and BiometricPrompt CryptoObjects.', 'https://developer.android.com/training/sign-in/biometric-auth', 'ANDROID', '229 reactions'],
        ['Cloudflare Blog', 'Encrypted Client Hello (ECH) & DNS-over-HTTPS Deployment', 'Preventing passive SNI inspection on TLS 1.3 handshakes across global edge networks.', 'https://blog.cloudflare.com/encrypted-client-hello/', 'TLS 1.3', '215 reactions'],
        ['IETF Datatracker', 'HTTP/3 & QUIC Transport Security Properties (RFC 9000)', 'Encrypted transport headers, 0-RTT considerations, and connection migration resilience.', 'https://datatracker.ietf.org/doc/html/rfc9000', 'QUIC', '198 reactions'],
        ['Kotlin Blog', 'Structured Concurrency & Coroutines in Mobile Networking', 'Deterministic cancellation scopes and Flow backpressure for responsive mobile apps.', 'https://kotlinlang.org/docs/coroutines-overview.html', 'KOTLIN', '186 reactions'],
        ['PostgreSQL / MariaDB', 'Prepared Statements & Timing-Safe Token Verification', 'Eliminating SQL injection and timing side-channels in stateless REST backends.', 'https://mariadb.com/kb/en/prepared-statements/', 'BACKEND', '174 reactions'],
        ['W3C Security', 'Content Security Policy Level 3 & Trusted Types', 'Hardening web portals against DOM XSS with strict script-src nonces and policy checks.', 'https://www.w3.org/TR/CSP3/', 'CSP', '169 reactions'],
        ['WebKit Blog', 'Intelligent Tracking Prevention & Bounce Tracking Mitigations', 'Detecting and purging redirect-based CNAME and link-decoration tracking states.', 'https://webkit.org/tracking-prevention/', 'WEBKIT', '161 reactions'],
        ['OWASP Foundation', 'OWASP Mobile Application Security Verification Standard (MASVS)', 'Cryptographic storage, network pinning, and platform interaction hardening checklists.', 'https://mas.owasp.org/MASVS/', 'OWASP', '154 reactions'],
        ['Linux Kernel', 'Landlock & seccomp-bpf Process Isolation Patterns', 'Unprivileged sandboxing primitives for isolating helper processes and parsers.', 'https://docs.kernel.org/userspace-api/landlock.html', 'LINUX', '149 reactions'],
        ['FIDO Alliance', 'Passkeys & WebAuthn Phishing-Resistant Authentication', 'Origin-bound public-key credentials eliminating shared-secret replay attacks.', 'https://fidoalliance.org/passkeys/', 'WEBAUTHN', '141 reactions'],
        ['OpenSSL / BoringSSL', 'Post-Quantum Hybrid Key Exchange (ML-KEM / X25519)', 'Deploying X25519Kyber768 hybrid key agreement to protect against harvest-now-decrypt-later.', 'https://csrc.nist.gov/projects/post-quantum-cryptography', 'PQC', '135 reactions'],
        ['Let\'s Encrypt', 'Automated ACME Short-Lived Certificates & CT Monitoring', 'Reducing certificate lifetimes and enforcing Certificate Transparency audit logs.', 'https://letsencrypt.org/docs/', 'PKI', '128 reactions'],
        ['Jetpack Compose', 'Edge-to-Edge WindowInsets & Adaptive Material 3 Architecture', 'Building responsive Android UIs with Lifecycle-aware StateFlow collection.', 'https://developer.android.com/develop/ui/compose/layouts/insets', 'COMPOSE', '120 reactions'],
        ['SQLite / Room', 'WAL Mode & Encrypted Local-First Sync Conflict Resolution', 'Timestamp-ordered client-first merge strategies for offline-capable mobile storage.', 'https://www.sqlite.org/wal.html', 'STORAGE', '114 reactions'],
    ];

    $out = [];
    foreach ($entries as $idx => $e) {
        $out[] = [
            'id' => 'news-curated-' . ($idx + 1),
            'section' => 'news',
            'category' => 'news',
            'source' => $e[0],
            'title' => $e[1],
            'summary' => $e[2],
            'url' => $e[3],
            'image' => '',
            'avatar' => '',
            'meta_left' => $e[0],
            'meta_right' => $e[5],
            'metric' => $e[5],
            'badge' => $e[4],
            'published_at' => $now,
        ];
    }
    return $out;
}

function sb_fetch_live_news(): array
{
    $items = [];
    for ($p = 1; $p <= 2; $p++) {
        $devArticles = sb_http_get_json("https://dev.to/api/articles?per_page=30&page={$p}", 5);
        if (!is_array($devArticles)) {
            continue;
        }
        foreach ($devArticles as $idx => $art) {
            if (!is_array($art) || empty($art['title']) || empty($art['url'])) {
                continue;
            }
            $tags = is_array($art['tag_list'] ?? null) ? array_slice($art['tag_list'], 0, 2) : ['tech'];
            $metricStr = ($art['positive_reactions_count'] ?? 0) . ' reactions';
            $items[] = [
                'id' => 'news-dev-' . ($art['id'] ?? "{$p}-{$idx}"),
                'section' => 'news',
                'category' => 'news',
                'source' => 'DEV Community',
                'title' => trim((string)$art['title']),
                'summary' => trim((string)($art['description'] ?? 'Engineering write-up and technical discussion.')),
                'url' => (string)$art['url'],
                'image' => !empty($art['social_image']) ? (string)$art['social_image'] : (!empty($art['cover_image']) ? (string)$art['cover_image'] : ''),
                'avatar' => (string)($art['user']['profile_image_90'] ?? ''),
                'meta_left' => '@' . ($art['user']['username'] ?? 'dev'),
                'meta_right' => $metricStr,
                'metric' => $metricStr,
                'badge' => strtoupper((string)($tags[0] ?? 'TECH')),
                'published_at' => (string)($art['published_at'] ?? gmdate('c')),
            ];
        }
    }

    $hnTop = sb_http_get_json('https://hacker-news.firebaseio.com/v0/topstories.json', 4);
    $hnBest = sb_http_get_json('https://hacker-news.firebaseio.com/v0/beststories.json', 4);
    $candidateIds = [];
    foreach (array_merge(is_array($hnTop) ? array_slice($hnTop, 0, 25) : [], is_array($hnBest) ? array_slice($hnBest, 0, 20) : []) as $id) {
        if (is_int($id) || ctype_digit((string)$id)) {
            $candidateIds[(int)$id] = true;
        }
    }

    $fetchedHn = 0;
    foreach (array_keys($candidateIds) as $storyId) {
        if ($fetchedHn >= 30) {
            break;
        }
        $story = sb_http_get_json(sprintf('https://hacker-news.firebaseio.com/v0/item/%d.json', $storyId), 2);
        if (!is_array($story) || empty($story['title'])) {
            continue;
        }
        $fetchedHn++;
        $storyUrl = !empty($story['url'])
            ? (string)$story['url']
            : sprintf('https://news.ycombinator.com/item?id=%d', (int)$story['id']);
        $host = parse_url($storyUrl, PHP_URL_HOST) ?: 'news.ycombinator.com';
        $metricStr = (int)($story['score'] ?? 0) . ' pts';
        $items[] = [
            'id' => 'news-hn-' . (int)$story['id'],
            'section' => 'news',
            'category' => 'news',
            'source' => 'Hacker News',
            'title' => trim((string)$story['title']),
            'summary' => 'Discussion via ' . $host . ' (' . (int)($story['descendants'] ?? 0) . ' comments).',
            'url' => $storyUrl,
            'image' => '',
            'avatar' => '',
            'meta_left' => (string)$host,
            'meta_right' => $metricStr,
            'metric' => $metricStr,
            'badge' => 'HN',
            'published_at' => gmdate('c', (int)($story['time'] ?? time())),
        ];
    }

    if (count($items) < 18) {
        $items = array_merge($items, sb_curated_tech_news_pool());
    }

    return sb_dedupe_by_url($items, 150);
}

function sb_curated_github_pool(): array
{
    $now = gmdate('c');
    $repos = [
        ['gorhill/uBlock', 'Efficient wide-spectrum content blocker for browsers.', 'https://github.com/gorhill/uBlock', 'JavaScript', '48,500 ★'],
        ['AdguardTeam/AdguardFilters', 'AdGuard filter lists for network and cosmetic ad/tracker blocking.', 'https://github.com/AdguardTeam/AdguardFilters', 'FilterList', '3,900 ★'],
        ['brave/brave-browser', 'Next-generation Chromium privacy browser with built-in shields.', 'https://github.com/brave/brave-browser', 'C++', '18,200 ★'],
        ['GrapheneOS/Vanadium', 'Privacy and security hardened Chromium-based browser and WebView.', 'https://github.com/GrapheneOS/Vanadium', 'C++', '2,400 ★'],
        ['mullvad/mullvadvpn-app', 'The Mullvad VPN client app for desktop and mobile platforms.', 'https://github.com/mullvad/mullvadvpn-app', 'Rust', '5,600 ★'],
        ['WireGuard/wireguard-android', 'Official Android client for fast, modern, encrypted WireGuard tunnels.', 'https://github.com/WireGuard/wireguard-android', 'Kotlin', '2,700 ★'],
        ['bitwarden/clients', 'Bitwarden cross-platform encrypted password manager clients.', 'https://github.com/bitwarden/clients', 'TypeScript', '9,500 ★'],
        ['keepassxreboot/keepassxc', 'Cross-platform community-driven port of Keepass password manager.', 'https://github.com/keepassxreboot/keepassxc', 'C++', '18,600 ★'],
        ['localsend/localsend', 'Open-source cross-platform alternative to AirDrop over local Wi-Fi.', 'https://github.com/localsend/localsend', 'Dart', '54,000 ★'],
        ['tailscale/tailscale', 'Zero-config WireGuard mesh VPN for private cross-device networking.', 'https://github.com/tailscale/tailscale', 'Go', '20,400 ★'],
        ['square/okhttp', 'Square\'s meticulous HTTP client for Android and JVM applications.', 'https://github.com/square/okhttp', 'Kotlin', '46,000 ★'],
        ['rust-lang/rust', 'Empowering everyone to build reliable and memory-safe systems software.', 'https://github.com/rust-lang/rust', 'Rust', '99,000 ★'],
        ['caddyserver/caddy', 'Fast, multi-platform web server with automatic HTTPS certificates.', 'https://github.com/caddyserver/caddy', 'Go', '60,500 ★'],
        ['signalapp/Signal-Android', 'Private encrypted messenger client for Android.', 'https://github.com/signalapp/Signal-Android', 'Kotlin', '26,200 ★'],
        ['curl/curl', 'Command-line tool and library for transferring data with URLs.', 'https://github.com/curl/curl', 'C', '36,400 ★'],
        ['torproject/tor', 'Anonymity network routing encrypted traffic across community relays.', 'https://github.com/torproject/tor', 'C', '3,800 ★'],
        ['immich-app/immich', 'High-performance self-hosted photo and video backup solution.', 'https://github.com/immich-app/immich', 'TypeScript', '56,000 ★'],
        ['AppFlowy-IO/AppFlowy', 'Open-source privacy-first workspace built with Rust and Flutter.', 'https://github.com/AppFlowy-IO/AppFlowy', 'Rust', '59,000 ★'],
    ];

    $out = [];
    foreach ($repos as $idx => $r) {
        $out[] = [
            'id' => 'gh-curated-' . ($idx + 1),
            'section' => 'github',
            'category' => 'github',
            'source' => 'GitHub',
            'title' => $r[0],
            'summary' => $r[1],
            'url' => $r[2],
            'image' => '',
            'avatar' => '',
            'meta_left' => $r[3],
            'meta_right' => $r[4],
            'metric' => $r[4],
            'badge' => strtoupper($r[3]),
            'published_at' => $now,
        ];
    }
    return $out;
}

function sb_fetch_live_github(array $excludeUrls = []): array
{
    $sinceDate = gmdate('Y-m-d', time() - (21 * 86400));
    $queries = [
        "pushed:>={$sinceDate} stars:>50",
        "pushed:>={$sinceDate} language:Kotlin stars:>15",
        "pushed:>={$sinceDate} language:Rust stars:>25",
    ];

    $items = [];
    foreach ($queries as $q) {
        $url = 'https://api.github.com/search/repositories?q=' . urlencode($q) . "&sort=stars&order=desc&per_page=35&page=1";
        $data = sb_http_get_json($url, 6);
        if (!is_array($data) || !is_array($data['items'] ?? null)) {
            continue;
        }
        foreach ($data['items'] as $repo) {
            if (!is_array($repo) || empty($repo['full_name']) || empty($repo['html_url'])) {
                continue;
            }
            $repoUrlKey = strtolower(rtrim((string)$repo['html_url'], '/'));
            if (isset($excludeUrls[$repoUrlKey])) {
                continue;
            }
            $lang = (string)($repo['language'] ?? 'Code');
            $stars = (int)($repo['stargazers_count'] ?? 0);
            $forks = (int)($repo['forks_count'] ?? 0);
            $avatarUrl = (string)($repo['owner']['avatar_url'] ?? '');
            $metricStr = number_format($stars) . ' ★ · ' . number_format($forks) . ' forks';
            $items[] = [
                'id' => 'gh-' . ($repo['id'] ?? md5((string)$repo['html_url'])),
                'section' => 'github',
                'category' => 'github',
                'source' => 'GitHub',
                'title' => (string)$repo['full_name'],
                'summary' => trim((string)($repo['description'] ?? 'Active open-source repository on GitHub.')),
                'url' => (string)$repo['html_url'],
                'image' => $avatarUrl,
                'avatar' => $avatarUrl,
                'meta_left' => $lang,
                'meta_right' => $metricStr,
                'metric' => number_format($stars) . ' ★',
                'badge' => strtoupper($lang),
                'published_at' => (string)($repo['pushed_at'] ?? gmdate('c')),
            ];
        }
    }

    if (count($items) < 18) {
        foreach (sb_curated_github_pool() as $repoItem) {
            $repoUrlKey = strtolower(rtrim((string)$repoItem['url'], '/'));
            if (!isset($excludeUrls[$repoUrlKey])) {
                $items[] = $repoItem;
            }
        }
    }

    return sb_dedupe_by_url($items, 150);
}

function sb_curated_web_highlights_pool(): array
{
    $now = gmdate('c');
    $entries = [
        ['EFF Surveillance Self-Defense', 'EFF Surveillance Self-Defense Guide', 'Practical threat modeling and encrypted communication playbooks for everyday browsing.', 'https://ssd.eff.org/', 'PRIVACY', 'Essential Guide'],
        ['Privacy Guides', 'Privacy Guides — Independent Browser & VPN Benchmarks', 'Community-audited recommendations for threat-resilient browsers, DNS, and encryption.', 'https://www.privacyguides.org/en/', 'AUDIT', 'Peer Reviewed'],
        ['MDN Web Docs', 'MDN Web Security & Same-Origin Policy Reference', 'Authoritative guidance on CORS, CSP, Subresource Integrity, and secure cookies.', 'https://developer.mozilla.org/en-US/docs/Web/Security', 'STANDARDS', 'Documentation'],
        ['EFF Cover Your Tracks', 'Browser Fingerprinting Entropy Diagnostic', 'Understand canvas, WebGL, AudioContext, and user-agent entropy vectors.', 'https://coveryourtracks.eff.org/', 'FINGERPRINT', 'Live Tool'],
        ['OpenSSF', 'OpenSSF Best Practices & Supply Chain Security', 'Criteria for reproducible builds, signed releases, and dependency auditing.', 'https://best.openssf.org/', 'SUPPLY CHAIN', 'Verified'],
        ['Certificate Transparency', 'Certificate Transparency Public Audit Logs', 'Real-time cryptographic ledger detecting misissued TLS certificates.', 'https://certificate.transparency.dev/', 'TLS AUDIT', 'Protocol'],
        ['DNS Privacy', 'DNS-over-HTTPS (RFC 8484) & QNAME Minimization', 'Eliminating plaintext DNS queries on untrusted local and ISP networks.', 'https://dnsprivacy.org/', 'DNS', 'RFC 8484'],
        ['Tor Metrics', 'Tor Relay & Onion Routing Transparency Portal', 'Live metrics and architectural specifications for multi-hop circuit anonymity.', 'https://metrics.torproject.org/', 'NETWORK', 'Live Metrics'],
        ['W3C Privacy', 'W3C Privacy Principles & Threat Mitigations', 'Core ethical and technical architecture rules for user-respecting user agents.', 'https://www.w3.org/TR/privacy-principles/', 'W3C', 'Specification'],
        ['Reproducible Builds', 'Verifiable Binary Builds & SHA-256 Attestation', 'Ensuring distributed APK and desktop binaries match audited source code.', 'https://reproducible-builds.org/', 'INTEGRITY', 'Verification'],
        ['Mozilla Observatory', 'HTTP Security Header & TLS Grading Baseline', 'Checking Strict-Transport-Security, Referrer-Policy, and Frame-Options compliance.', 'https://developer.mozilla.org/en-US/observatory', 'HEADERS', 'Scanner'],
        ['CryptPad', 'Zero-Knowledge Encrypted Collaborative Documents', 'End-to-end encrypted document sharing without server plaintext visibility.', 'https://cryptpad.fr/', 'E2EE', 'Zero-Knowledge'],
        ['NoScript', 'Script Blocking & XSS Sanitization Reference', 'Granular execution policies preventing unauthorized client-side scripting.', 'https://noscript.net/', 'SHIELD', 'Reference'],
        ['EasyList', 'EasyList & EasyPrivacy Filter Rule Syntax', 'Community-maintained domain and cosmetic filter rules powering ad/tracker blockers.', 'https://easylist.to/', 'FILTERS', 'Daily Rules'],
        ['WireGuard', 'Cryptographic Noise Protocol VPN Architecture', 'Minimalist kernel-space encrypted tunneling with Noise_IKpsk2 handshakes.', 'https://www.wireguard.com/protocol/', 'CRYPTO', 'Whitepaper'],
        ['IETF TLS 1.3', 'TLS 1.3 Transport Security Standard (RFC 8446)', 'Forward-secret handshake protocol removing legacy weak ciphers.', 'https://datatracker.ietf.org/doc/html/rfc8446', 'RFC 8446', 'Standard'],
        ['Signal Protocol', 'Double Ratchet & X3DH Cryptographic Specification', 'Forward secrecy and post-compromise security for encrypted messaging and sync.', 'https://signal.org/docs/', 'E2EE', 'Protocol'],
        ['Android Security', 'Android App Sandbox & Scoped Storage Architecture', 'OS-level UID isolation and zero-permission Photo Picker security boundaries.', 'https://source.android.com/docs/security/overview/app-security', 'ANDROID', 'Architecture'],
    ];

    $out = [];
    foreach ($entries as $idx => $e) {
        $out[] = [
            'id' => 'hl-curated-' . ($idx + 1),
            'section' => 'highlights',
            'category' => 'highlights',
            'source' => $e[0],
            'title' => $e[1],
            'summary' => $e[2],
            'url' => $e[3],
            'image' => '',
            'avatar' => '',
            'meta_left' => parse_url($e[3], PHP_URL_HOST) ?: 'silentbot.online',
            'meta_right' => $e[5],
            'metric' => $e[5],
            'badge' => $e[4],
            'published_at' => $now,
        ];
    }
    return $out;
}

function sb_fetch_web_highlights(?PDO $pdo, array $excludeUrls = []): array
{
    $highlights = [];

    if ($pdo instanceof PDO) {
        try {
            $stmt = $pdo->query("SHOW TABLES LIKE 'silent_browser_portal_sections'");
            if ($stmt && $stmt->fetchColumn()) {
                $q = $pdo->query("SELECT id, section_key, title, subtitle, url, badge_text FROM silent_browser_portal_sections WHERE is_active = 1 ORDER BY sort_order ASC, id DESC LIMIT 50");
                foreach ($q->fetchAll() as $row) {
                    if (empty($row['title']) || empty($row['url'])) {
                        continue;
                    }
                    $urlKey = strtolower(rtrim((string)$row['url'], '/'));
                    if (isset($excludeUrls[$urlKey])) {
                        continue;
                    }
                    $highlights[] = [
                        'id' => 'hl-db-' . $row['id'],
                        'section' => 'highlights',
                        'category' => 'highlights',
                        'source' => strtoupper((string)($row['section_key'] ?? 'HIGHLIGHT')),
                        'title' => (string)$row['title'],
                        'summary' => (string)($row['subtitle'] ?? 'Curated highlight from Silent Browser portal.'),
                        'url' => (string)$row['url'],
                        'image' => '',
                        'avatar' => '',
                        'meta_left' => parse_url((string)$row['url'], PHP_URL_HOST) ?: 'silentbot.online',
                        'meta_right' => 'Curated',
                        'metric' => 'Curated',
                        'badge' => (string)($row['badge_text'] ?: 'PICK'),
                        'published_at' => gmdate('c'),
                    ];
                }
            }
        } catch (Throwable $e) {
            error_log('[SilentBrowser API] Highlights DB query skipped: ' . $e->getMessage());
        }
    }

    // Live Web Highlights from Lobsters engineering & security feed (distinct from DEV.to, HN, and GitHub)
    $lobsters = sb_http_get_json('https://lobste.rs/hottest.json', 4);
    if (is_array($lobsters)) {
        foreach (array_slice($lobsters, 0, 25) as $idx => $entry) {
            if (!is_array($entry) || empty($entry['title'])) {
                continue;
            }
            $entryUrl = !empty($entry['url']) ? (string)$entry['url'] : (string)($entry['comments_url'] ?? '');
            if ($entryUrl === '') {
                continue;
            }
            $urlKey = strtolower(rtrim($entryUrl, '/'));
            if (isset($excludeUrls[$urlKey])) {
                continue;
            }
            $tags = is_array($entry['tags'] ?? null) ? $entry['tags'] : ['web'];
            $metricStr = (int)($entry['score'] ?? 0) . ' pts · ' . (int)($entry['comment_count'] ?? 0) . ' comments';
            $highlights[] = [
                'id' => 'hl-lob-' . ($entry['short_id'] ?? $idx),
                'section' => 'highlights',
                'category' => 'highlights',
                'source' => 'Lobsters',
                'title' => trim((string)$entry['title']),
                'summary' => 'Featured engineering & security link via ' . (parse_url($entryUrl, PHP_URL_HOST) ?: 'lobste.rs') . '.',
                'url' => $entryUrl,
                'image' => '',
                'avatar' => '',
                'meta_left' => parse_url($entryUrl, PHP_URL_HOST) ?: 'lobste.rs',
                'meta_right' => $metricStr,
                'metric' => (int)($entry['score'] ?? 0) . ' pts',
                'badge' => strtoupper((string)($tags[0] ?? 'HIGHLIGHT')),
                'published_at' => (string)($entry['created_at'] ?? gmdate('c')),
            ];
        }
    }

    foreach (sb_curated_web_highlights_pool() as $curatedItem) {
        $urlKey = strtolower(rtrim((string)$curatedItem['url'], '/'));
        if (!isset($excludeUrls[$urlKey])) {
            $highlights[] = $curatedItem;
        }
    }

    return sb_dedupe_by_url($highlights, 150);
}

function sb_get_feed_bundle(?PDO $pdo, bool $forceRefresh = false): array
{
    $cacheFile = sys_get_temp_dir() . '/silent_browser_live_feed_v4.json';

    if (!$forceRefresh && is_readable($cacheFile)) {
        $age = time() - (int)filemtime($cacheFile);
        if ($age >= 0 && $age < FEED_CACHE_TTL_SEC) {
            $cached = json_decode((string)file_get_contents($cacheFile), true);
            if (
                is_array($cached) &&
                !empty($cached['sections']['news']) &&
                !empty($cached['sections']['github']) &&
                !empty($cached['sections']['highlights'])
            ) {
                $cached['cache_age_sec'] = $age;
                $cached['from_cache'] = true;
                return $cached;
            }
        }
    }

    $news = sb_fetch_live_news();
    $usedUrls = [];
    foreach ($news as $it) {
        if (!empty($it['url'])) {
            $usedUrls[strtolower(rtrim((string)$it['url'], '/'))] = true;
        }
    }

    $github = sb_fetch_live_github($usedUrls);
    foreach ($github as $it) {
        if (!empty($it['url'])) {
            $usedUrls[strtolower(rtrim((string)$it['url'], '/'))] = true;
        }
    }

    $highlights = sb_fetch_web_highlights($pdo, $usedUrls);

    $bundle = [
        'generated_at' => gmdate('c'),
        'updated_utc' => gmdate('Y-m-d H:i:s') . ' UTC',
        'cache_age_sec' => 0,
        'from_cache' => false,
        'auto_refresh_sec' => FEED_CACHE_TTL_SEC,
        'sections' => [
            'news' => $news,
            'github' => $github,
            'highlights' => $highlights,
        ],
    ];

    if (!empty($news) && !empty($github) && !empty($highlights)) {
        @file_put_contents($cacheFile, json_encode($bundle, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE), LOCK_EX);
    }

    return $bundle;
}

function sb_paginate(array $items, int $page, int $perPage): array
{
    $safePerPage = max(1, min(24, $perPage));
    $maxPool = $safePerPage * MAX_FEED_PAGES;
    $cappedItems = array_slice($items, 0, $maxPool);

    $totalItems = count($cappedItems);
    $totalPages = max(1, min(MAX_FEED_PAGES, (int)ceil($totalItems / $safePerPage)));
    $clampedPage = max(1, min($page, $totalPages));
    $offset = ($clampedPage - 1) * $safePerPage;
    $slice = array_slice($cappedItems, $offset, $safePerPage);

    return [
        'page' => $clampedPage,
        'per_page' => $safePerPage,
        'total_items' => $totalItems,
        'total_pages' => $totalPages,
        'max_pages' => MAX_FEED_PAGES,
        'has_more' => $clampedPage < $totalPages,
        'items' => array_values($slice),
    ];
}

function sb_is_terms_accepted(array $body): bool
{
    $raw = $body['agree_terms'] ?? $body['terms_accepted'] ?? false;
    if (is_bool($raw)) {
        return $raw;
    }
    if (is_int($raw)) {
        return $raw === 1;
    }
    $str = strtolower(trim((string)$raw));
    return in_array($str, ['1', 'true', 'yes', 'accept', 'accepted', 'on'], true);
}

// ---------------------------------------------------------------------------
// ROUTER & ACTION DISPATCHER
// ---------------------------------------------------------------------------
$action = strtolower(trim((string)($_GET['action'] ?? $_POST['action'] ?? 'feed')));
$pdo = sb_get_pdo($dbHost, $dbPort, $dbName, $dbUser, $dbPass);
$clientIp = sb_client_ip();

// 1. HEALTH CHECK (?action=health)
if ($action === 'health') {
    $dbHealthy = false;
    $dbLatencyMs = null;

    try {
        if ($pdo instanceof PDO) {
            $start = microtime(true);
            $stmt = $pdo->query('SELECT 1');
            $dbHealthy = ($stmt !== false && (int)$stmt->fetchColumn() === 1);
            $dbLatencyMs = round((microtime(true) - $start) * 1000, 2);
        }
    } catch (Throwable $e) {
        error_log('[SilentBrowser HealthCheck DB Error] ' . $e->getMessage());
        $dbHealthy = false;
    }

    $isHealthy = $dbHealthy && is_writable(sys_get_temp_dir());
    http_response_code($isHealthy ? 200 : 503);

    echo json_encode([
        'ok'          => $isHealthy,
        'status'      => $isHealthy ? 'ok' : 'degraded',
        'service'     => 'silent-browser-api',
        'php_version' => PHP_VERSION,
        'checks'      => [
            'database'      => $dbHealthy ? 'connected' : 'error',
            'db_latency_ms' => $dbLatencyMs,
        ],
        'timestamp'   => gmdate('c'),
    ], JSON_UNESCAPED_SLASHES);
    exit;
}

// 1b. STATUS (?action=status)
if ($action === 'status') {
    $tableCount = 0;
    if ($pdo instanceof PDO) {
        try {
            $res = $pdo->query("SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = " . $pdo->quote($dbName));
            $tableCount = (int)($res ? $res->fetchColumn() : 0);
        } catch (Throwable) {}
    }
    echo json_encode([
        'ok' => true,
        'status' => 'online',
        'service' => 'Silent Browser Production Feed, 2FA, Sync & Support Ticket API',
        'version' => '0.0.8',
        'android_version' => '16.0',
        'portal' => $portalUrl,
        'webhooks_endpoint' => $portalUrl . 'webhooks',
        'timestamp' => gmdate('c'),
        'database_connected' => $pdo instanceof PDO,
        'table_count' => $tableCount,
        'smtp_configured' => ($smtpHost !== '' && $smtpUser !== '' && $smtpPass !== ''),
        'unified_support_tickets' => true,
        'terms_consent_enforced' => true,
        'two_factor_enforced' => true,
        'conflict_resolution' => 'local_storage_priority',
        'max_pages_per_section' => MAX_FEED_PAGES,
        'auto_refresh_sec' => FEED_CACHE_TTL_SEC,
    ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
    exit;
}

// 2. RELEASES
if ($action === 'releases') {
    $releases = [
        'windows' => [
            'platform' => 'desktop-win',
            'name' => 'Windows 64-bit Setup (x64 NSIS Installer)',
            'version_name' => '0.0.8',
            'version_code' => 8,
            'package' => 'SilentBrowser-Setup-0.0.8-x64.exe',
            'download_url' => $portalUrl . 'releases/SilentBrowser-Setup-0.0.8-x64.exe',
            'checksum_url' => $portalUrl . 'releases/SHA256SUMS.txt',
            'sha256' => '15a99555a95073b96c4cc5083bc8469838b75d29627f588ceb6b20d8bc44d9a5',
            'status' => 'AVAILABLE',
            'notes' => 'Electron 34 + TypeScript Windows x64 NSIS installer with selectable directory, EasyList/EasyPrivacy shield, AES-256-GCM vault & auto-lock.',
        ],
        'windows_portable' => [
            'platform' => 'desktop-win-portable',
            'name' => 'Windows 64-bit Portable (x64 Standalone)',
            'version_name' => '0.0.8',
            'version_code' => 8,
            'package' => 'SilentBrowser-Portable-0.0.8-x64.exe',
            'download_url' => $portalUrl . 'releases/SilentBrowser-Portable-0.0.8-x64.exe',
            'checksum_url' => $portalUrl . 'releases/SHA256SUMS.txt',
            'sha256' => '1071bee377d4f7c0dfea6b7a165e9d71dcdf6fbc6e6d96f89b5c7ba322ab9de8',
            'status' => 'AVAILABLE',
            'notes' => 'Zero-install standalone portable Windows 64-bit executable (SilentBrowserPortable).',
        ],
        'windows_ia32' => [
            'platform' => 'desktop-win-ia32',
            'name' => 'Windows 32-bit Setup (ia32 NSIS Installer)',
            'version_name' => '0.0.8',
            'version_code' => 8,
            'package' => 'SilentBrowser-Setup-0.0.8-ia32.exe',
            'download_url' => $portalUrl . 'releases/SilentBrowser-Setup-0.0.8-ia32.exe',
            'checksum_url' => $portalUrl . 'releases/SHA256SUMS.txt',
            'sha256' => '',
            'status' => 'AVAILABLE',
            'notes' => 'Electron 34 Windows 32-bit (ia32 / x86) NSIS installer with full EasyList shield and DPAPI vault.',
        ],
        'windows_ia32_portable' => [
            'platform' => 'desktop-win-ia32-portable',
            'name' => 'Windows 32-bit Portable (ia32 Standalone)',
            'version_name' => '0.0.8',
            'version_code' => 8,
            'package' => 'SilentBrowser-Portable-0.0.8-ia32.exe',
            'download_url' => $portalUrl . 'releases/SilentBrowser-Portable-0.0.8-ia32.exe',
            'checksum_url' => $portalUrl . 'releases/SHA256SUMS.txt',
            'sha256' => '',
            'status' => 'AVAILABLE',
            'notes' => 'Zero-install standalone portable Windows 32-bit (ia32) executable.',
        ],
        'android' => [
            'platform' => 'android',
            'name' => 'Android (Jetpack Compose AAB / APK)',
            'version_name' => '16.0',
            'version_code' => 16,
            'package' => 'silent-browser-v16.0-android.apk',
            'download_url' => $portalUrl . '#downloads',
            'checksum_url' => $portalUrl . 'releases/SHA256SUMS.txt',
            'sha256' => '64353295d335228580e1837e906f9eeeeeb3c0550d65eeaea9459459a9ebbe6d',
            'status' => 'LATEST RELEASE v16.0 (BUILD 16)',
            'notes' => 'Android native build v16.0 (Build 16) with biometric lock, adblocker engine, Global Rotate system orientation, and proximity panic wipe.',
        ],
    ];

    if ($pdo instanceof PDO) {
        try {
            $stmt = $pdo->query("SELECT platform, version_name, version_code, download_url, sha256_hex, release_notes FROM silent_browser_releases WHERE is_latest = 1");
            foreach ($stmt->fetchAll() as $row) {
                $p = $row['platform'];
                if ($p === 'desktop-win' && isset($releases['windows'])) {
                    $releases['windows']['version_name'] = $row['version_name'];
                    $releases['windows']['version_code'] = (int)$row['version_code'];
                    continue;
                }
                if (isset($releases[$p])) {
                    $releases[$p]['version_name'] = $row['version_name'];
                    $releases[$p]['version_code'] = (int)$row['version_code'];
                    $releases[$p]['notes'] = $row['release_notes'] ?: $releases[$p]['notes'];
                }
            }
        } catch (Throwable) {}
    }

    foreach ($releases as $k => $rel) {
        $pkgName = basename((string)($rel['package'] ?? ''));
        $localPath = __DIR__ . '/releases/' . $pkgName;
        $hasLocalFile = ($pkgName !== '' && is_file($localPath));
        $releases[$k]['artifact_present'] = $hasLocalFile;
        if ($hasLocalFile) {
            $releases[$k]['sha256'] = hash_file('sha256', $localPath);
            $releases[$k]['size_bytes'] = filesize($localPath);
            $releases[$k]['status'] = 'AVAILABLE';
        } elseif (($rel['status'] ?? '') === 'AVAILABLE') {
            $releases[$k]['status'] = 'EXTERNAL_OR_PENDING_UPLOAD';
        }
    }

    echo json_encode([
        'ok' => true,
        'status' => 'success',
        'portal' => $portalUrl,
        'releases' => array_values($releases),
        'platforms' => $releases,
    ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
    exit;
}

// 3. RELAYS
if ($action === 'relays') {
    $relays = [
        ['node_code' => 'CH-ZRH-01', 'label' => 'Zurich Privacy Relay', 'region' => 'Zurich, Switzerland', 'protocol' => 'socks5', 'host' => '185.220.101.42', 'port' => 1080, 'latency_ms' => 18, 'is_active' => 1],
        ['node_code' => 'NL-AMS-02', 'label' => 'Amsterdam Privacy Relay', 'region' => 'Amsterdam, Netherlands', 'protocol' => 'socks5', 'host' => '195.35.39.21', 'port' => 1080, 'latency_ms' => 24, 'is_active' => 1],
        ['node_code' => 'SE-ARN-03', 'label' => 'Stockholm Stealth Relay', 'region' => 'Stockholm, Sweden', 'protocol' => 'socks5', 'host' => '193.138.218.72', 'port' => 1080, 'latency_ms' => 31, 'is_active' => 1],
        ['node_code' => 'DE-FRA-04', 'label' => 'Frankfurt HTTPS Relay', 'region' => 'Frankfurt, Germany', 'protocol' => 'https', 'host' => '149.202.180.9', 'port' => 443, 'latency_ms' => 22, 'is_active' => 1],
        ['node_code' => 'SG-SIN-05', 'label' => 'Singapore Asia Node', 'region' => 'Singapore', 'protocol' => 'socks5', 'host' => '103.253.41.88', 'port' => 1080, 'latency_ms' => 55, 'is_active' => 1],
    ];

    if ($pdo instanceof PDO) {
        try {
            $stmt = $pdo->query("SELECT node_code, label, region, protocol, host, port, latency_ms, is_active FROM silent_browser_relay_nodes WHERE is_active = 1");
            $dbRelays = $stmt->fetchAll();
            if (!empty($dbRelays)) {
                $relays = $dbRelays;
            }
        } catch (Throwable) {}
    }

    echo json_encode(['ok' => true, 'relays' => $relays], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
    exit;
}

// 4. REGISTER (Requires Terms Acceptance + Dispatches Welcome & 2FA Email)
if ($action === 'register') {
    if (!sb_rate_limit_check('register_ip', $clientIp, 5, 900)) {
        http_response_code(429);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Too many registration requests. Please wait 15 minutes before trying again.']);
        exit;
    }

    $rawInput = file_get_contents('php://input');
    $body = is_string($rawInput) && $rawInput !== '' ? json_decode($rawInput, true) : $_POST;
    if (!is_array($body)) {
        $body = [];
    }

    $email = strtolower(trim((string)($body['email'] ?? '')));
    $password = (string)($body['password'] ?? '');
    $displayNameInput = trim((string)($body['display_name'] ?? ''));
    $agreeTerms = sb_is_terms_accepted($body);

    if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
        http_response_code(400);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Please provide a valid email address.']);
        exit;
    }
    if (strlen($password) < 6 || strlen($password) > 128) {
        http_response_code(400);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Password must be between 6 and 128 characters.']);
        exit;
    }
    if (!$agreeTerms) {
        http_response_code(400);
        echo json_encode([
            'ok' => false,
            'status' => 'error',
            'terms_status' => 'required',
            'message' => 'Please review and accept the Terms & Conditions before creating your account.',
        ]);
        exit;
    }

    if (!$pdo instanceof PDO) {
        http_response_code(503);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Account service temporarily unavailable.']);
        exit;
    }

    try {
        $check = $pdo->prepare('SELECT id FROM users WHERE email = ? LIMIT 1');
        $check->execute([$email]);
        if ($check->fetch()) {
            http_response_code(409);
            echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'An account with this email already exists. Please sign in instead.']);
            exit;
        }

        $publicUid = bin2hex(random_bytes(8));
        $hash = password_hash($password, PASSWORD_BCRYPT);
        $displayName = $displayNameInput !== '' ? substr($displayNameInput, 0, 120) : explode('@', $email)[0];

        $insert = $pdo->prepare('INSERT INTO users (public_uid, email, display_name, password_hash, status) VALUES (?, ?, ?, ?, "active")');
        $insert->execute([$publicUid, $email, $displayName, $hash]);
        $userId = (int)$pdo->lastInsertId();

        $code = sprintf('%06d', random_int(100000, 999999));
        $expiresAt = date('Y-m-d H:i:s', time() + (15 * 60));

        $stmtCode = $pdo->prepare('INSERT INTO user_2fa_codes (user_id, email, code, purpose, is_used, expires_at) VALUES (?, ?, ?, "register", 0, ?)');
        $stmtCode->execute([$userId, $email, $code, $expiresAt]);

        $subject = "Welcome to Silent Browser - Terms Accepted & 2FA Code [{$code}]";
        $htmlBody = sb_email_welcome_with_terms($email, $code);
        $smtpResult = sb_send_smtp_mail($email, $displayName, $subject, $htmlBody);

        try {
            $audit = $pdo->prepare("INSERT INTO silent_browser_audit_logs (user_id, event_type, platform, ip_address, details_json) VALUES (?, 'user.register_with_terms', 'web', ?, ?)");
            $audit->execute([$userId, $clientIp, json_encode(['terms_agreed' => true, 'smtp_sent' => $smtpResult['ok']])]);
        } catch (Throwable) {}

        echo json_encode([
            'ok' => true,
            'status' => '2fa_required',
            'email' => $email,
            'terms_agreed' => true,
            'terms_status' => 'accepted',
            'message' => 'Account created with Terms accepted! Enter the 6-digit authorization code sent to your email.',
            'smtp_status' => $smtpResult['ok'] ? 'sent' : 'failed',
            'smtp_detail' => $smtpResult['error'] ?? 'Delivered via Hostinger SMTP',
        ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
        exit;
    } catch (Throwable $e) {
        error_log('[SilentBrowser API] Registration error: ' . $e->getMessage());
        http_response_code(500);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Unable to complete account registration right now.']);
        exit;
    }
}

// 5. LOGIN (Verifies Password & Dispatches 2FA Authorization Code Email)
if ($action === 'login') {
    if (!sb_rate_limit_check('login_ip', $clientIp, 10, 900)) {
        http_response_code(429);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Too many sign-in attempts. Please wait 15 minutes and try again.']);
        exit;
    }

    $rawInput = file_get_contents('php://input');
    $body = is_string($rawInput) && $rawInput !== '' ? json_decode($rawInput, true) : $_POST;
    if (!is_array($body)) {
        $body = [];
    }

    $email = strtolower(trim((string)($body['email'] ?? '')));
    $password = (string)($body['password'] ?? '');

    if (!filter_var($email, FILTER_VALIDATE_EMAIL) || $password === '') {
        http_response_code(400);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Email and password are required.']);
        exit;
    }

    if (!$pdo instanceof PDO) {
        http_response_code(503);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Account service temporarily unavailable.']);
        exit;
    }

    try {
        $stmt = $pdo->prepare('SELECT id, public_uid, email, display_name, password_hash, status FROM users WHERE email = ? LIMIT 1');
        $stmt->execute([$email]);
        $user = $stmt->fetch();

        if (!$user || !password_verify($password, (string)$user['password_hash'])) {
            http_response_code(401);
            echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Invalid email address or password.']);
            exit;
        }

        if (($user['status'] ?? 'active') !== 'active') {
            http_response_code(403);
            echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'This account is currently suspended.']);
            exit;
        }

        $pdo->prepare('UPDATE user_2fa_codes SET is_used = 1 WHERE email = ? AND purpose = "login" AND is_used = 0')->execute([$email]);
        sb_rate_limit_reset('2fa_guess', $email);

        $userId = (int)$user['id'];
        $displayName = $user['display_name'] ?: explode('@', $email)[0];

        $code = sprintf('%06d', random_int(100000, 999999));
        $expiresAt = date('Y-m-d H:i:s', time() + (15 * 60));

        $stmtCode = $pdo->prepare('INSERT INTO user_2fa_codes (user_id, email, code, purpose, is_used, expires_at) VALUES (?, ?, ?, "login", 0, ?)');
        $stmtCode->execute([$userId, $email, $code, $expiresAt]);

        $ua = (string)($_SERVER['HTTP_USER_AGENT'] ?? 'Silent Browser Client');
        $subject = "Silent Browser Security - Login Authorization Code [{$code}]";
        $htmlBody = sb_email_2fa_login($email, $code, $clientIp, $ua);
        $smtpResult = sb_send_smtp_mail($email, $displayName, $subject, $htmlBody);

        try {
            $audit = $pdo->prepare("INSERT INTO silent_browser_audit_logs (user_id, event_type, platform, ip_address, details_json) VALUES (?, 'user.login_2fa_dispatched', 'web', ?, ?)");
            $audit->execute([$userId, $clientIp, json_encode(['smtp_sent' => $smtpResult['ok']])]);
        } catch (Throwable) {}

        echo json_encode([
            'ok' => true,
            'status' => '2fa_required',
            'email' => $email,
            'message' => 'Password verified! Enter the 6-digit 2FA authorization code dispatched to your email.',
            'smtp_status' => $smtpResult['ok'] ? 'sent' : 'failed',
            'smtp_detail' => $smtpResult['error'] ?? 'Delivered via Hostinger SMTP',
        ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
        exit;
    } catch (Throwable $e) {
        error_log('[SilentBrowser API] Login error: ' . $e->getMessage());
        http_response_code(500);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Unable to process sign-in request right now.']);
        exit;
    }
}

// 6. VERIFY 2FA CODE (With Brute-Force Lockout)
if ($action === 'verify_2fa') {
    $rawInput = file_get_contents('php://input');
    $body = is_string($rawInput) && $rawInput !== '' ? json_decode($rawInput, true) : $_POST;
    if (!is_array($body)) {
        $body = [];
    }

    $email = strtolower(trim((string)($body['email'] ?? '')));
    $code = preg_replace('/[^0-9]/', '', (string)($body['code'] ?? ''));

    if (!filter_var($email, FILTER_VALIDATE_EMAIL) || strlen($code) !== 6) {
        http_response_code(400);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Valid email and 6-digit 2FA code are required.']);
        exit;
    }

    if (!$pdo instanceof PDO) {
        http_response_code(503);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Account service temporarily unavailable.']);
        exit;
    }

    if (!sb_rate_limit_check('2fa_guess', $email, MAX_2FA_ATTEMPTS, 900, false)) {
        $pdo->prepare('UPDATE user_2fa_codes SET is_used = 1 WHERE email = ? AND is_used = 0')->execute([$email]);
        http_response_code(429);
        echo json_encode([
            'ok' => false,
            'status' => 'error',
            'message' => 'Too many incorrect 2FA attempts. Active codes have been invalidated—please request a new code.',
        ]);
        exit;
    }

    try {
        $stmt = $pdo->prepare(
            'SELECT id, user_id, email, code, purpose, expires_at
             FROM user_2fa_codes
             WHERE email = ? AND code = ? AND is_used = 0 AND expires_at > NOW()
             ORDER BY id DESC LIMIT 1'
        );
        $stmt->execute([$email, $code]);
        $row = $stmt->fetch();

        if (!$row) {
            sb_rate_limit_check('2fa_guess', $email, MAX_2FA_ATTEMPTS, 900, true);
            http_response_code(401);
            echo json_encode([
                'ok' => false,
                'status' => 'error',
                'message' => 'Invalid or expired 6-digit authorization code. Check your email or resend a new code.',
            ]);
            exit;
        }

        sb_rate_limit_reset('2fa_guess', $email);
        $pdo->prepare('UPDATE user_2fa_codes SET is_used = 1 WHERE id = ?')->execute([$row['id']]);

        $uStmt = $pdo->prepare('SELECT id, public_uid, email, display_name FROM users WHERE email = ? LIMIT 1');
        $uStmt->execute([$email]);
        $user = $uStmt->fetch();

        if (!$user) {
            http_response_code(404);
            echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Account not found.']);
            exit;
        }

        $userId = (int)$user['id'];
        $rawToken = bin2hex(random_bytes(32));
        $tokenHash = hash('sha256', $rawToken);
        $expires = date('Y-m-d H:i:s', time() + (30 * 86400));
        $clientPlatform = sb_detect_client_platform($body);
        $deviceName = $clientPlatform === 'android'
            ? 'Silent Browser Android'
            : ($clientPlatform === 'desktop' ? 'Silent Browser Desktop' : 'Silent Browser Web Portal');

        $sess = $pdo->prepare(
            'INSERT INTO user_sessions (user_id, token_hash, device_id, device_name, platform, ip_address, user_agent, expires_at)
             VALUES (?, ?, ?, ?, ?, ?, ?, ?)'
        );
        $sess->execute([
            $userId,
            $tokenHash,
            'sb-' . substr(bin2hex(random_bytes(6)), 0, 12),
            $deviceName,
            $clientPlatform,
            $clientIp,
            substr((string)($_SERVER['HTTP_USER_AGENT'] ?? 'Silent Browser Client'), 0, 255),
            $expires,
        ]);

        $pdo->prepare('UPDATE users SET last_login_at = NOW() WHERE id = ?')->execute([$userId]);

        if ($row['purpose'] === 'login') {
            $displayName = $user['display_name'] ?: explode('@', $email)[0];
            sb_send_smtp_mail(
                $email,
                $displayName,
                'Silent Browser Security - New 2FA Session Authorized',
                sb_email_login_verified($email, $clientIp)
            );
        }

        try {
            $audit = $pdo->prepare("INSERT INTO silent_browser_audit_logs (user_id, event_type, platform, ip_address, details_json) VALUES (?, 'user.login_2fa_success', ?, ?, ?)");
            $audit->execute([$userId, $clientPlatform, $clientIp, json_encode(['code_id' => $row['id'], 'purpose' => $row['purpose']])]);
        } catch (Throwable) {}

        $userSettings = sb_fetch_user_settings($pdo, $userId);

        echo json_encode([
            'ok' => true,
            'status' => 'success',
            'token' => $rawToken,
            'email' => $user['email'],
            'public_uid' => $user['public_uid'],
            'display_name' => $user['display_name'],
            'platform' => $clientPlatform,
            'theme' => (string)($userSettings['theme'] ?? 'white'),
            'theme_updated_at' => (int)($userSettings['theme_updated_at'] ?? 0),
            'news_feed_enabled' => !empty($userSettings['news_feed_enabled']),
            'news_feed_updated_at' => (int)($userSettings['news_feed_updated_at'] ?? 0),
            'settings' => $userSettings,
            'message' => 'Two-Factor Authentication verified! Session active.',
        ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
        exit;
    } catch (Throwable $e) {
        error_log('[SilentBrowser API] 2FA verify error: ' . $e->getMessage());
        http_response_code(500);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Verification failed due to a server error.']);
        exit;
    }
}

// 7. RESEND 2FA CODE
if ($action === 'send_2fa' || $action === 'resend_2fa') {
    $rawInput = file_get_contents('php://input');
    $body = is_string($rawInput) && $rawInput !== '' ? json_decode($rawInput, true) : $_POST;
    if (!is_array($body)) {
        $body = [];
    }
    $email = strtolower(trim((string)($body['email'] ?? '')));

    if (!filter_var($email, FILTER_VALIDATE_EMAIL)) {
        http_response_code(400);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Valid email address is required.']);
        exit;
    }

    if (!sb_rate_limit_check('resend_2fa', $clientIp . ':' . $email, 3, 600)) {
        http_response_code(429);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Please wait a few minutes before requesting another 2FA code.']);
        exit;
    }

    if (!$pdo instanceof PDO) {
        http_response_code(503);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Account service temporarily unavailable.']);
        exit;
    }

    try {
        $uStmt = $pdo->prepare('SELECT id, display_name, status FROM users WHERE email = ? LIMIT 1');
        $uStmt->execute([$email]);
        $user = $uStmt->fetch();

        $smtpStatus = 'skipped';
        if ($user && ($user['status'] ?? 'active') === 'active') {
            $pdo->prepare('UPDATE user_2fa_codes SET is_used = 1 WHERE email = ? AND is_used = 0')->execute([$email]);
            sb_rate_limit_reset('2fa_guess', $email);

            $userId = (int)$user['id'];
            $displayName = $user['display_name'] ?: explode('@', $email)[0];

            $code = sprintf('%06d', random_int(100000, 999999));
            $expiresAt = date('Y-m-d H:i:s', time() + (15 * 60));

            $stmtCode = $pdo->prepare('INSERT INTO user_2fa_codes (user_id, email, code, purpose, is_used, expires_at) VALUES (?, ?, ?, "login", 0, ?)');
            $stmtCode->execute([$userId, $email, $code, $expiresAt]);

            $ua = (string)($_SERVER['HTTP_USER_AGENT'] ?? 'Silent Browser Client');
            $subject = "Silent Browser Security - New 2FA Authorization Code [{$code}]";
            $htmlBody = sb_email_2fa_login($email, $code, $clientIp, $ua);
            $smtpResult = sb_send_smtp_mail($email, $displayName, $subject, $htmlBody);
            $smtpStatus = $smtpResult['ok'] ? 'sent' : 'failed';
        }

        echo json_encode([
            'ok' => true,
            'status' => 'success',
            'smtp_status' => $smtpStatus,
            'message' => 'If an account matches that email, a fresh 6-digit 2FA authorization code has been dispatched.',
        ]);
        exit;
    } catch (Throwable $e) {
        error_log('[SilentBrowser API] Resend 2FA error: ' . $e->getMessage());
        http_response_code(500);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Unable to dispatch 2FA code right now.']);
        exit;
    }
}

// 8. ME / PROFILE
if ($action === 'me' || $action === 'profile') {
    $user = sb_get_auth_user($pdo);
    if (!$user) {
        http_response_code(401);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Unauthorized or expired session.']);
        exit;
    }

    $userId = (int)$user['user_id'];
    $syncCount = 0;
    $sessionsCount = 1;
    try {
        $q = $pdo->prepare('SELECT COUNT(*) FROM browsing_sync_items WHERE user_id = ? AND is_deleted = 0');
        $q->execute([$userId]);
        $syncCount = (int)$q->fetchColumn();

        $sq = $pdo->prepare('SELECT COUNT(*) FROM user_sessions WHERE user_id = ? AND expires_at > NOW()');
        $sq->execute([$userId]);
        $sessionsCount = max(1, (int)$sq->fetchColumn());
    } catch (Throwable) {}

    $settings = sb_fetch_user_settings($pdo, $userId);
    $resolvedTheme = (string)($settings['theme'] ?? 'white');
    $resolvedThemeUpdatedAt = (int)($settings['theme_updated_at'] ?? 0);

    echo json_encode([
        'ok' => true,
        'status' => 'success',
        'email' => $user['email'],
        'public_uid' => $user['public_uid'],
        'display_name' => $user['display_name'],
        'two_factor_enabled' => (bool)($user['two_factor_enabled'] ?? false),
        'two_factor_method' => (string)($user['two_factor_method'] ?? 'email'),
        'security_alerts' => isset($user['security_alerts']) ? (bool)$user['security_alerts'] : true,
        'biometric_enabled' => isset($user['biometric_enabled']) ? (bool)$user['biometric_enabled'] : true,
        'version' => (string)(($user['app_version'] ?? '') !== '' ? $user['app_version'] : '0.0.8'),
        'created_at' => $user['created_at'] ?? null,
        'last_login_at' => $user['last_login_at'] ?? null,
        'password_changed_at' => $user['password_changed_at'] ?? null,
        'synced_items_count' => $syncCount,
        'active_sessions_count' => $sessionsCount,
        'theme' => $resolvedTheme,
        'theme_preference' => $resolvedTheme,
        'theme_updated_at' => $resolvedThemeUpdatedAt,
        'news_feed_enabled' => !empty($settings['news_feed_enabled']),
        'news_feed_updated_at' => (int)($settings['news_feed_updated_at'] ?? 0),
        'settings' => $settings,
    ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
    exit;
}

// 8.2 UPDATE PROFILE
if ($action === 'update_profile') {
    if (!sb_rate_limit_check('update_profile_ip', $clientIp, 20, 900)) {
        http_response_code(429);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Too many profile updates. Please wait 15 minutes.']);
        exit;
    }

    $user = sb_get_auth_user($pdo);
    if (!$user) {
        http_response_code(401);
        echo json_encode(['ok' => false, 'status' => 'unauthorized', 'message' => 'Unauthorized or expired session.']);
        exit;
    }

    $rawInput = file_get_contents('php://input');
    $body = is_string($rawInput) && $rawInput !== '' ? json_decode($rawInput, true) : $_POST;
    if (!is_array($body)) {
        $body = [];
    }

    $userId = (int)$user['user_id'];
    $displayName = trim(preg_replace('/[\r\n\t]+/', ' ', (string)($body['display_name'] ?? $user['display_name'] ?? '')));
    if (strlen($displayName) < 1 || strlen($displayName) > 120) {
        http_response_code(400);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Display name must be between 1 and 120 characters.']);
        exit;
    }

    $appVersion = trim((string)($body['app_version'] ?? $body['version'] ?? $user['app_version'] ?? '0.0.8'));
    if (!preg_match('/^\d+\.\d+\.\d+$/', $appVersion)) {
        $appVersion = (string)(($user['app_version'] ?? '') !== '' ? $user['app_version'] : '0.0.8');
    }

    $securityAlerts = array_key_exists('security_alerts', $body)
        ? ((filter_var($body['security_alerts'], FILTER_VALIDATE_BOOLEAN, FILTER_NULL_ON_FAILURE) ?? !empty($body['security_alerts'])) ? 1 : 0)
        : (isset($user['security_alerts']) ? (int)$user['security_alerts'] : 1);

    $biometricEnabled = array_key_exists('biometric_enabled', $body)
        ? ((filter_var($body['biometric_enabled'], FILTER_VALIDATE_BOOLEAN, FILTER_NULL_ON_FAILURE) ?? !empty($body['biometric_enabled'])) ? 1 : 0)
        : (isset($user['biometric_enabled']) ? (int)$user['biometric_enabled'] : 1);

    try {
        $upd = $pdo->prepare(
            'UPDATE users
             SET display_name = ?, app_version = ?, security_alerts = ?, biometric_enabled = ?
             WHERE id = ?'
        );
        $upd->execute([$displayName, $appVersion, $securityAlerts, $biometricEnabled, $userId]);

        $platform = sb_detect_client_platform($body);
        try {
            $audit = $pdo->prepare("INSERT INTO silent_browser_audit_logs (user_id, event_type, platform, ip_address, details_json) VALUES (?, 'user.profile_updated', ?, ?, ?)");
            $audit->execute([$userId, $platform, $clientIp, json_encode([
                'display_name' => $displayName,
                'security_alerts' => $securityAlerts === 1,
                'biometric_enabled' => $biometricEnabled === 1,
            ])]);
        } catch (Throwable) {}

        echo json_encode([
            'ok' => true,
            'status' => 'success',
            'email' => $user['email'],
            'public_uid' => $user['public_uid'],
            'display_name' => $displayName,
            'security_alerts' => $securityAlerts === 1,
            'biometric_enabled' => $biometricEnabled === 1,
            'two_factor_enabled' => (bool)($user['two_factor_enabled'] ?? false),
            'version' => $appVersion,
            'message' => 'Account profile updated successfully.',
        ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
        exit;
    } catch (Throwable $e) {
        error_log('[SilentBrowser API] update_profile failed: ' . $e->getMessage());
        http_response_code(500);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Unable to update profile right now.']);
        exit;
    }
}

// 8.4 CHANGE PASSWORD
if ($action === 'change_password') {
    if (!sb_rate_limit_check('change_password_ip', $clientIp, 8, 900)) {
        http_response_code(429);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Too many password update attempts. Please wait 15 minutes.']);
        exit;
    }

    $user = sb_get_auth_user($pdo);
    if (!$user) {
        http_response_code(401);
        echo json_encode(['ok' => false, 'status' => 'unauthorized', 'message' => 'Unauthorized or expired session.']);
        exit;
    }

    $rawInput = file_get_contents('php://input');
    $body = is_string($rawInput) && $rawInput !== '' ? json_decode($rawInput, true) : $_POST;
    if (!is_array($body)) {
        $body = [];
    }

    $currentPassword = (string)($body['current_password'] ?? '');
    $newPassword = (string)($body['new_password'] ?? '');
    $confirmPassword = array_key_exists('confirm_password', $body) ? (string)$body['confirm_password'] : $newPassword;
    $revokeOthers = !array_key_exists('revoke_other_sessions', $body)
        || (filter_var($body['revoke_other_sessions'], FILTER_VALIDATE_BOOLEAN, FILTER_NULL_ON_FAILURE) ?? !empty($body['revoke_other_sessions']));

    if ($currentPassword === '' || $newPassword === '') {
        http_response_code(400);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Current password and new password are required.']);
        exit;
    }
    if (strlen($newPassword) < 6 || strlen($newPassword) > 128) {
        http_response_code(400);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'New password must be between 6 and 128 characters.']);
        exit;
    }
    if ($newPassword !== $confirmPassword) {
        http_response_code(400);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'New password and confirmation do not match.']);
        exit;
    }
    if ($newPassword === $currentPassword) {
        http_response_code(400);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'New password must differ from your current password.']);
        exit;
    }

    $userId = (int)$user['user_id'];
    $sessionId = (int)$user['session_id'];

    try {
        $pwStmt = $pdo->prepare('SELECT password_hash, display_name, email, security_alerts FROM users WHERE id = ? LIMIT 1');
        $pwStmt->execute([$userId]);
        $pwRow = $pwStmt->fetch();
        if (!$pwRow || !password_verify($currentPassword, (string)$pwRow['password_hash'])) {
            http_response_code(403);
            echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Current password is incorrect.']);
            exit;
        }

        $newHash = password_hash($newPassword, PASSWORD_DEFAULT);
        $pdo->beginTransaction();
        $upd = $pdo->prepare('UPDATE users SET password_hash = ?, password_changed_at = NOW() WHERE id = ?');
        $upd->execute([$newHash, $userId]);

        $revokedCount = 0;
        if ($revokeOthers) {
            $delSess = $pdo->prepare('DELETE FROM user_sessions WHERE user_id = ? AND id != ?');
            $delSess->execute([$userId, $sessionId]);
            $revokedCount = $delSess->rowCount();
        }
        $pdo->commit();

        $platform = sb_detect_client_platform($body);
        $ua = (string)($_SERVER['HTTP_USER_AGENT'] ?? 'Silent Browser Client');
        $smtpResult = ['ok' => false, 'error' => 'Alerts disabled'];
        if (!isset($pwRow['security_alerts']) || (int)$pwRow['security_alerts'] === 1) {
            $smtpResult = sb_send_smtp_mail(
                (string)$pwRow['email'],
                (string)($pwRow['display_name'] ?: $pwRow['email']),
                'Silent Browser Security - Password Changed',
                sb_email_password_changed((string)$pwRow['email'], (string)$pwRow['display_name'], $clientIp, $ua, $revokedCount)
            );
        }

        try {
            $audit = $pdo->prepare("INSERT INTO silent_browser_audit_logs (user_id, event_type, platform, ip_address, details_json) VALUES (?, 'user.password_changed', ?, ?, ?)");
            $audit->execute([$userId, $platform, $clientIp, json_encode([
                'revoked_other_sessions' => $revokedCount,
                'smtp_sent' => $smtpResult['ok'],
            ])]);
        } catch (Throwable) {}

        echo json_encode([
            'ok' => true,
            'status' => 'success',
            'revoked_other_sessions' => $revokedCount,
            'smtp_status' => $smtpResult['ok'] ? 'sent' : 'skipped',
            'password_changed_at' => gmdate('Y-m-d H:i:s'),
            'message' => $revokedCount > 0
                ? "Password updated! {$revokedCount} other session(s) signed out."
                : 'Password updated successfully.',
        ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
        exit;
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        error_log('[SilentBrowser API] change_password failed: ' . $e->getMessage());
        http_response_code(500);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Unable to change password right now.']);
        exit;
    }
}

// 8.6 SYSTEM SETTINGS (GET / POST)
if ($action === 'settings' || $action === 'get_settings' || $action === 'update_settings') {
    $user = sb_get_auth_user($pdo);
    if (!$user || !$pdo instanceof PDO) {
        http_response_code(401);
        echo json_encode(['ok' => false, 'status' => 'unauthorized', 'message' => 'Unauthorized or expired session.']);
        exit;
    }
    $userId = (int)$user['user_id'];
    $method = strtoupper((string)($_SERVER['REQUEST_METHOD'] ?? 'GET'));

    if ($action === 'get_settings' || ($action === 'settings' && $method === 'GET')) {
        $settings = sb_fetch_user_settings($pdo, $userId);
        echo json_encode([
            'ok' => true,
            'status' => 'success',
            'resolution' => 'server_authoritative',
            'theme' => (string)($settings['theme'] ?? 'white'),
            'theme_updated_at' => (int)($settings['theme_updated_at'] ?? 0),
            'news_feed_enabled' => !empty($settings['news_feed_enabled']),
            'news_feed_updated_at' => (int)($settings['news_feed_updated_at'] ?? 0),
            'news_resolution' => 'server_authoritative',
            'settings' => $settings,
            'timestamp' => time(),
        ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
        exit;
    }

    $rawInput = file_get_contents('php://input');
    $body = is_string($rawInput) && $rawInput !== '' ? json_decode($rawInput, true) : $_POST;
    if (!is_array($body)) {
        $body = [];
    }
    $incoming = (isset($body['settings']) && is_array($body['settings'])) ? $body['settings'] : $body;

    try {
        $savedMeta = sb_save_user_settings_with_meta($pdo, $userId, $incoming);
        $savedSettings = $savedMeta['settings'];
        $platform = sb_detect_client_platform($body);
        try {
            $audit = $pdo->prepare("INSERT INTO silent_browser_audit_logs (user_id, event_type, platform, ip_address, details_json) VALUES (?, 'user.settings_updated', ?, ?, ?)");
            $audit->execute([$userId, $platform, $clientIp, json_encode([
                'theme' => $savedMeta['theme'],
                'theme_updated_at' => $savedMeta['theme_updated_at'],
                'theme_resolution' => $savedMeta['resolution'],
                'news_feed_enabled' => $savedMeta['news_feed_enabled'],
                'news_feed_updated_at' => $savedMeta['news_feed_updated_at'],
                'news_resolution' => $savedMeta['news_resolution'],
                'search_engine_id' => $savedSettings['search_engine_id'] ?? 'silent',
                'settings_version' => $savedSettings['settings_version'] ?? 1,
            ])]);
        } catch (Throwable) {}

        echo json_encode([
            'ok' => true,
            'status' => 'success',
            'resolution' => $savedMeta['resolution'],
            'theme' => $savedMeta['theme'],
            'theme_updated_at' => $savedMeta['theme_updated_at'],
            'news_feed_enabled' => $savedMeta['news_feed_enabled'],
            'news_feed_updated_at' => $savedMeta['news_feed_updated_at'],
            'news_resolution' => $savedMeta['news_resolution'],
            'settings' => $savedSettings,
            'message' => 'System settings & theme preference saved and synchronized.',
            'timestamp' => time(),
        ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
        exit;
    } catch (Throwable $e) {
        error_log('[SilentBrowser API] settings update failed: ' . $e->getMessage());
        http_response_code(500);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Unable to save system settings right now.']);
        exit;
    }
}

// 8.8 ACTIVE SESSIONS & AUDIT HISTORY
if ($action === 'sessions') {
    $user = sb_get_auth_user($pdo);
    if (!$user) {
        http_response_code(401);
        echo json_encode(['ok' => false, 'status' => 'unauthorized', 'message' => 'Unauthorized or expired session.']);
        exit;
    }
    $userId = (int)$user['user_id'];
    $currentSessionId = (int)$user['session_id'];

    try {
        $sStmt = $pdo->prepare(
            'SELECT id, device_id, device_name, platform, ip_address, user_agent, last_used_at, expires_at, created_at
             FROM user_sessions
             WHERE user_id = ? AND expires_at > NOW()
             ORDER BY last_used_at DESC, id DESC LIMIT 20'
        );
        $sStmt->execute([$userId]);
        $sessions = [];
        foreach ($sStmt->fetchAll() as $row) {
            $sessions[] = [
                'id' => (int)$row['id'],
                'device_id' => (string)$row['device_id'],
                'device_name' => (string)($row['device_name'] ?: 'Silent Browser Client'),
                'platform' => (string)$row['platform'],
                'ip_address' => (string)$row['ip_address'],
                'user_agent' => substr((string)$row['user_agent'], 0, 120),
                'last_used_at' => $row['last_used_at'] ?: $row['created_at'],
                'expires_at' => $row['expires_at'],
                'created_at' => $row['created_at'],
                'is_current' => ((int)$row['id'] === $currentSessionId),
            ];
        }

        $aStmt = $pdo->prepare(
            'SELECT event_type, platform, ip_address, created_at
             FROM silent_browser_audit_logs
             WHERE user_id = ?
             ORDER BY id DESC LIMIT 10'
        );
        $aStmt->execute([$userId]);
        $auditEvents = $aStmt->fetchAll();

        echo json_encode([
            'ok' => true,
            'status' => 'success',
            'sessions' => $sessions,
            'audit_events' => $auditEvents,
        ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
        exit;
    } catch (Throwable $e) {
        error_log('[SilentBrowser API] sessions fetch failed: ' . $e->getMessage());
        http_response_code(500);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Unable to load active sessions.']);
        exit;
    }
}

// 8.9 REVOKE OTHER SESSIONS
if ($action === 'revoke_other_sessions') {
    $user = sb_get_auth_user($pdo);
    if (!$user) {
        http_response_code(401);
        echo json_encode(['ok' => false, 'status' => 'unauthorized', 'message' => 'Unauthorized or expired session.']);
        exit;
    }
    $userId = (int)$user['user_id'];
    $currentSessionId = (int)$user['session_id'];

    $rawInput = file_get_contents('php://input');
    $body = is_string($rawInput) && $rawInput !== '' ? json_decode($rawInput, true) : $_POST;
    if (!is_array($body)) {
        $body = [];
    }
    $targetId = isset($body['session_id']) ? (int)$body['session_id'] : 0;

    try {
        if ($targetId > 0) {
            if ($targetId === $currentSessionId) {
                http_response_code(400);
                echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Use Sign Out to end your current session.']);
                exit;
            }
            $del = $pdo->prepare('DELETE FROM user_sessions WHERE user_id = ? AND id = ? AND id != ?');
            $del->execute([$userId, $targetId, $currentSessionId]);
        } else {
            $del = $pdo->prepare('DELETE FROM user_sessions WHERE user_id = ? AND id != ?');
            $del->execute([$userId, $currentSessionId]);
        }
        $revoked = $del->rowCount();

        $platform = sb_detect_client_platform($body);
        try {
            $audit = $pdo->prepare("INSERT INTO silent_browser_audit_logs (user_id, event_type, platform, ip_address, details_json) VALUES (?, 'user.sessions_revoked', ?, ?, ?)");
            $audit->execute([$userId, $platform, $clientIp, json_encode(['revoked_count' => $revoked, 'target_id' => $targetId])]);
        } catch (Throwable) {}

        echo json_encode([
            'ok' => true,
            'status' => 'success',
            'revoked_count' => $revoked,
            'message' => $revoked > 0
                ? "Signed out {$revoked} other device session(s)."
                : 'No other active device sessions found.',
        ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
        exit;
    } catch (Throwable $e) {
        error_log('[SilentBrowser API] revoke_other_sessions failed: ' . $e->getMessage());
        http_response_code(500);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Unable to revoke sessions right now.']);
        exit;
    }
}

// 9. LOGOUT
if ($action === 'logout') {
    $authHeader = sb_get_authorization_header();
    if (preg_match('/^Bearer\s+([A-Za-z0-9\-._~+\/]+=*)$/', $authHeader, $m)) {
        $token = trim($m[1]);
        if ($pdo instanceof PDO && $token !== '') {
            try {
                $pdo->prepare('DELETE FROM user_sessions WHERE token_hash = ?')->execute([hash('sha256', $token)]);
            } catch (Throwable) {}
        }
    }
    echo json_encode(['ok' => true, 'status' => 'success', 'message' => 'Successfully signed out.']);
    exit;
}

// 9.5 TOGGLE 2FA
if ($action === 'toggle_2fa') {
    if (!sb_rate_limit_check('toggle_2fa_ip', $clientIp, 12, 900)) {
        http_response_code(429);
        echo json_encode(['ok' => false, 'error' => 'Too many 2FA update attempts. Please wait 15 minutes.']);
        exit;
    }

    if (!$pdo instanceof PDO) {
        http_response_code(500);
        echo json_encode(['ok' => false, 'error' => 'Database connection unavailable']);
        exit;
    }
    $authHeader = sb_get_authorization_header();
    $token = '';
    if (preg_match('/^Bearer\s+([A-Za-z0-9\-._~+\/]+=*)$/', $authHeader, $matches)) {
        $token = $matches[1];
    }

    $rawBody = file_get_contents('php://input');
    $data = json_decode($rawBody ?: '', true);
    if (!is_array($data)) {
        $data = $_POST;
    }

    if ($token === '') {
        $candidateToken = (string)($data['token'] ?? ($_POST['token'] ?? ''));
        if ($candidateToken !== '' && preg_match('/^[A-Za-z0-9\-._~+\/]+=*$/', $candidateToken)) {
            $token = $candidateToken;
        }
    }

    if ($token === '') {
        http_response_code(401);
        echo json_encode(['ok' => false, 'status' => 'unauthorized', 'error' => 'Unauthorized or missing bearer token']);
        exit;
    }

    $tokenHash = hash('sha256', $token);
    $stmt = $pdo->prepare(
        'SELECT u.id, u.email, u.password_hash, u.app_version, u.two_factor_enabled
         FROM user_sessions s
         INNER JOIN users u ON u.id = s.user_id
         WHERE s.token_hash = :token_hash AND s.expires_at > NOW() AND u.status = "active"
         LIMIT 1'
    );
    $stmt->execute([':token_hash' => $tokenHash]);
    $user = $stmt->fetch();

    if (!$user) {
        http_response_code(401);
        echo json_encode(['ok' => false, 'status' => 'unauthorized', 'error' => 'Invalid or expired session']);
        exit;
    }

    if (!is_array($data) || !array_key_exists('enabled', $data)) {
        http_response_code(400);
        echo json_encode(['ok' => false, 'status' => 'error', 'error' => 'Request body must include "enabled"']);
        exit;
    }

    $rawEnabled = $data['enabled'];
    $enabledBool = is_bool($rawEnabled) ? $rawEnabled : filter_var($rawEnabled, FILTER_VALIDATE_BOOLEAN, FILTER_NULL_ON_FAILURE);
    if ($enabledBool === null) {
        http_response_code(400);
        echo json_encode(['ok' => false, 'status' => 'error', 'error' => 'Invalid "enabled" parameter']);
        exit;
    }

    // Require re-authentication with current password before toggling status
    $currentPassword = (string)($data['current_password'] ?? ($data['password'] ?? ''));
    if ($currentPassword === '') {
        http_response_code(400);
        echo json_encode(['ok' => false, 'status' => 'error', 'error' => 'Current password is required to toggle Two-Factor Authentication']);
        exit;
    }

    if (!password_verify($currentPassword, (string)$user['password_hash'])) {
        http_response_code(403);
        echo json_encode(['ok' => false, 'status' => 'forbidden', 'error' => 'Current password is incorrect']);
        exit;
    }

    $newEnabled = $enabledBool ? 1 : 0;
    if ($newEnabled === 1) {
        $code = trim((string)($data['code'] ?? ''));
        if ($code !== '' && !preg_match('/^\d{6}$/', $code)) {
            http_response_code(400);
            echo json_encode(['ok' => false, 'status' => 'error', 'error' => 'Verification code must be 6 digits']);
            exit;
        }
    }

    try {
        $pdo->beginTransaction();
        $update = $pdo->prepare(
            'UPDATE users
             SET two_factor_enabled = :enabled,
                 two_factor_updated_at = CURRENT_TIMESTAMP
             WHERE id = :id'
        );
        $update->execute([
            ':enabled' => $newEnabled,
            ':id' => (int)$user['id'],
        ]);
        $pdo->commit();
    } catch (Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        error_log('[SilentBrowser API] toggle_2fa failed: ' . $e->getMessage());
        http_response_code(500);
        echo json_encode(['ok' => false, 'status' => 'error', 'error' => 'Failed to update 2FA setting.']);
        exit;
    }

    $platform = sb_detect_client_platform($data);
    try {
        $audit = $pdo->prepare("INSERT INTO silent_browser_audit_logs (user_id, event_type, platform, ip_address, details_json) VALUES (?, 'user.toggle_2fa', ?, ?, ?)");
        $audit->execute([(int)$user['id'], $platform, $clientIp, json_encode(['two_factor_enabled' => $newEnabled === 1])]);
    } catch (Throwable) {}

    $statusMsg = $newEnabled === 1
        ? 'Two-Factor Authentication is now enabled.'
        : 'Two-Factor Authentication is now disabled.';

    echo json_encode([
        'ok' => true,
        'status' => 'success',
        'two_factor_enabled' => $newEnabled === 1,
        'message' => $statusMsg,
        'version' => (string)(($user['app_version'] ?? '') !== '' ? $user['app_version'] : '0.0.8'),
    ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
    exit;
}

// 10. SYNC PULL
if ($action === 'sync_pull') {
    $user = sb_get_auth_user($pdo);
    if (!$user) {
        http_response_code(401);
        echo json_encode(['ok' => false, 'status' => 'unauthorized', 'message' => 'Unauthorized']);
        exit;
    }

    try {
        $settings = sb_fetch_user_settings($pdo, (int)$user['user_id']);
        $userTheme = sb_normalize_account_theme((string)($settings['theme'] ?? $user['theme_preference'] ?? 'white'), 'white');
        $userThemeUpdatedAt = (int)($settings['theme_updated_at'] ?? $user['theme_updated_at'] ?? 0);

        $stmt = $pdo->prepare(
            'SELECT client_item_id, item_type, title, url, folder_name AS folder, payload_json, version, UNIX_TIMESTAMP(client_updated_at) * 1000 AS client_timestamp, synced_at
             FROM browsing_sync_items
             WHERE user_id = ? AND is_deleted = 0
             ORDER BY synced_at DESC LIMIT 250'
        );
        $stmt->execute([$user['user_id']]);
        $items = $stmt->fetchAll();

        echo json_encode([
            'ok' => true,
            'status' => 'success',
            'theme' => $userTheme,
            'theme_updated_at' => $userThemeUpdatedAt,
            'news_feed_enabled' => !empty($settings['news_feed_enabled']),
            'news_feed_updated_at' => (int)($settings['news_feed_updated_at'] ?? 0),
            'settings' => $settings,
            'items' => $items,
            'conflict_resolution' => 'local_storage_priority',
            'timestamp' => time(),
        ]);
        exit;
    } catch (Throwable $e) {
        error_log('[SilentBrowser API] Sync pull error: ' . $e->getMessage());
        http_response_code(500);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Unable to pull sync state right now.']);
        exit;
    }
}

// 11. SYNC PUSH
if ($action === 'sync_push') {
    $user = sb_get_auth_user($pdo);
    if (!$user) {
        http_response_code(401);
        echo json_encode(['ok' => false, 'status' => 'unauthorized', 'message' => 'Unauthorized']);
        exit;
    }

    $rawInput = file_get_contents('php://input');
    $body = is_string($rawInput) && $rawInput !== '' ? json_decode($rawInput, true) : [];
    if (!is_array($body)) {
        $body = [];
    }
    $items = is_array($body['items'] ?? null) ? $body['items'] : [];

    $saved = 0;
    $pushedThemeMeta = null;
    try {
        if (isset($body['settings']) && is_array($body['settings'])) {
            $pushedThemeMeta = sb_save_user_settings_with_meta($pdo, (int)$user['user_id'], $body['settings']);
        }

        $stmt = $pdo->prepare(
            'INSERT INTO browsing_sync_items (user_id, client_item_id, item_type, title, url, folder_name, payload_json, client_updated_at, version)
             VALUES (?, ?, ?, ?, ?, ?, ?, FROM_UNIXTIME(?), 1)
             ON DUPLICATE KEY UPDATE
               title = IF(VALUES(client_updated_at) >= client_updated_at, VALUES(title), title),
               url = IF(VALUES(client_updated_at) >= client_updated_at, VALUES(url), url),
               folder_name = IF(VALUES(client_updated_at) >= client_updated_at, VALUES(folder_name), folder_name),
               payload_json = IF(VALUES(client_updated_at) >= client_updated_at, VALUES(payload_json), payload_json),
               client_updated_at = GREATEST(client_updated_at, VALUES(client_updated_at)),
               version = version + 1'
        );

        foreach (array_slice($items, 0, 500) as $it) {
            if (!is_array($it) || empty($it['url'])) {
                continue;
            }
            $url = substr((string)$it['url'], 0, 2048);
            $rawType = (string)($it['item_type'] ?? $it['type'] ?? 'bookmark');
            $type = in_array($rawType, ['bookmark', 'history', 'tab', 'reading_list', 'note'], true) ? $rawType : 'bookmark';
            // A URL can legitimately exist as both a bookmark and history
            // entry. Include the normalized type in the fallback key so those
            // records cannot collide on the unique (user_id, client_item_id)
            // constraint when clients omit an id.
            $fallbackClientId = md5($type . ':' . $url);
            $cid = substr((string)($it['client_item_id'] ?? $it['id'] ?? $fallbackClientId), 0, 128);
            $title = substr((string)($it['title'] ?? $url), 0, 500);
            $folder = substr((string)($it['folder'] ?? 'Favorites'), 0, 160);
            $tsMs = (int)($it['client_timestamp'] ?? (time() * 1000));
            $tsSec = max(1, (int)floor($tsMs / 1000));
            $payloadJson = json_encode([
                'category' => $it['category'] ?? 'General',
                'is_pinned' => !empty($it['is_pinned']),
                'visit_count' => (int)($it['visit_count'] ?? 0),
                'client_timestamp' => $tsMs,
            ], JSON_UNESCAPED_SLASHES);

            $stmt->execute([$user['user_id'], $cid, $type, $title, $url, $folder, $payloadJson, $tsSec]);
            $saved++;
        }

        $pushResponse = [
            'ok' => true,
            'status' => 'success',
            'saved_count' => $saved,
            'message' => 'Cloud sync push completed with local storage priority.',
            'timestamp' => time(),
        ];
        if (is_array($pushedThemeMeta)) {
            $pushResponse['theme'] = $pushedThemeMeta['theme'];
            $pushResponse['theme_updated_at'] = $pushedThemeMeta['theme_updated_at'];
            $pushResponse['resolution'] = $pushedThemeMeta['resolution'];
            $pushResponse['news_feed_enabled'] = $pushedThemeMeta['news_feed_enabled'];
            $pushResponse['news_feed_updated_at'] = $pushedThemeMeta['news_feed_updated_at'];
            $pushResponse['news_resolution'] = $pushedThemeMeta['news_resolution'];
            $pushResponse['settings'] = $pushedThemeMeta['settings'];
        }
        echo json_encode($pushResponse);
        exit;
    } catch (Throwable $e) {
        error_log('[SilentBrowser API] Sync push error: ' . $e->getMessage());
        http_response_code(500);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Unable to save cloud sync items right now.']);
        exit;
    }
}

/**
 * Synchronizes user theme preference using local-first millisecond timestamp comparison.
 * Expected JSON payload: { "theme": "white", "updated_at": 1796144280000 }
 */
function handleSyncTheme(PDO $pdo, int $userId): void
{
    if (($_SERVER['REQUEST_METHOD'] ?? 'GET') !== 'POST') {
        http_response_code(405);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Method not allowed']);
        return;
    }

    $rawInput = file_get_contents('php://input');
    $payload = json_decode($rawInput ?: '{}', true);
    if (!is_array($payload)) {
        $payload = [];
    }

    $rawThemeInput = isset($payload['theme']) ? strtolower(trim((string)$payload['theme'])) : '';
    $requestedTheme = $rawThemeInput !== '' ? sb_normalize_account_theme($rawThemeInput, '') : '';
    $clientUpdatedAt = isset($payload['updated_at']) ? (int)$payload['updated_at'] : 0;

    $stmt = $pdo->prepare('SELECT theme_preference, theme_updated_at FROM users WHERE id = :id LIMIT 1');
    $stmt->execute([':id' => $userId]);
    $row = $stmt->fetch(PDO::FETCH_ASSOC);

    if (!$row) {
        http_response_code(404);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Account not found']);
        return;
    }

    $serverTheme = sb_normalize_account_theme((string)($row['theme_preference'] ?? 'white'), 'white');
    $serverUpdatedAt = (int)$row['theme_updated_at'];

    if ($rawThemeInput === '') {
        echo json_encode([
            'ok' => true,
            'status' => 'ok',
            'resolution' => 'server_authoritative',
            'theme' => $serverTheme,
            'updated_at' => $serverUpdatedAt,
        ]);
        return;
    }

    if ($requestedTheme === '' || !in_array($requestedTheme, ALLOWED_THEMES, true)) {
        http_response_code(400);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Invalid theme value']);
        return;
    }

    if ($clientUpdatedAt >= $serverUpdatedAt) {
        $effectiveTimestamp = $clientUpdatedAt > 0 ? $clientUpdatedAt : (int)round(microtime(true) * 1000);
        $update = $pdo->prepare(
            'UPDATE users SET theme_preference = :theme, theme_updated_at = :updated_at WHERE id = :id'
        );
        $update->execute([
            ':theme' => $requestedTheme,
            ':updated_at' => $effectiveTimestamp,
            ':id' => $userId,
        ]);

        try {
            sb_save_user_settings($pdo, $userId, [
                'theme' => $requestedTheme,
                'theme_updated_at' => $effectiveTimestamp,
            ]);
        } catch (Throwable) {}

        echo json_encode([
            'ok' => true,
            'status' => 'ok',
            'resolution' => 'client_applied',
            'theme' => $requestedTheme,
            'updated_at' => $effectiveTimestamp,
        ]);
        return;
    }

    echo json_encode([
        'ok' => true,
        'status' => 'ok',
        'resolution' => 'remote_newer',
        'theme' => $serverTheme,
        'updated_at' => $serverUpdatedAt,
    ]);
}

// 11.5 SYNC THEME (Local-first millisecond timestamp resolution)
if ($action === 'sync_theme') {
    $user = sb_get_auth_user($pdo);
    if (!$user || !$pdo instanceof PDO) {
        http_response_code(401);
        echo json_encode(['ok' => false, 'status' => 'unauthorized', 'message' => 'Unauthorized']);
        exit;
    }
    handleSyncTheme($pdo, (int)$user['user_id']);
    exit;
}

// 12. CONTACT / SUPPORT AUTO-REPLY (Saves to silent_browser_support_tickets with source='web_form')
if ($action === 'contact' || $action === 'support_autoreply') {
    if (!sb_rate_limit_check('contact_ip', $clientIp, 5, 900)) {
        http_response_code(429);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Too many support submissions from this network. Please wait 15 minutes before sending another inquiry.']);
        exit;
    }

    $rawInput = file_get_contents('php://input');
    $body = is_string($rawInput) && $rawInput !== '' ? json_decode($rawInput, true) : $_POST;
    if (!is_array($body)) {
        $body = [];
    }

    foreach (['website', 'hp_field', 'company_website'] as $hpKey) {
        if (!empty($body[$hpKey]) && trim((string)$body[$hpKey]) !== '') {
            $fakeId = 'SB-' . strtoupper(substr(bin2hex(random_bytes(4)), 0, 8));
            echo json_encode([
                'ok' => true,
                'status' => 'success',
                'ticket_created' => true,
                'ticket_id' => $fakeId,
                'message' => "Ticket #{$fakeId} logged!",
            ]);
            exit;
        }
    }

    $name = substr(preg_replace('/[\r\n]+/', ' ', trim((string)($body['name'] ?? $body['full_name'] ?? 'Silent Browser User'))), 0, 160);
    if ($name === '') {
        $name = 'Silent Browser User';
    }
    $email = strtolower(trim((string)($body['email'] ?? '')));
    $category = trim((string)($body['category'] ?? $body['topic'] ?? ''));
    $rawSubject = preg_replace('/[\r\n]+/', ' ', trim((string)($body['subject'] ?? 'Support Inquiry')));
    if ($rawSubject === '') {
        $rawSubject = $category !== '' ? "{$category} Inquiry" : 'Support Inquiry';
    } elseif ($category !== '' && stripos($rawSubject, $category) === false) {
        $rawSubject = "[{$category}] {$rawSubject}";
    }
    $subject = substr($rawSubject, 0, 500);
    $message = substr(trim((string)($body['message'] ?? $body['body'] ?? '')), 0, 8000);

    if (!filter_var($email, FILTER_VALIDATE_EMAIL) || $message === '') {
        http_response_code(400);
        echo json_encode(['ok' => false, 'status' => 'error', 'message' => 'Please provide a valid email address and inquiry message.']);
        exit;
    }

    $ticketId = 'SB-' . strtoupper(substr(bin2hex(random_bytes(4)), 0, 8));

    $autoReplyHtml = sb_email_support_autoreply($name, $subject, $message, $ticketId);
    $autoReplyRes = sb_send_smtp_mail($email, $name, "Silent Bot LLC Support Auto-Reply [#{$ticketId}]", $autoReplyHtml);

    $forwardHtml = '<p><strong>Support Ticket:</strong> #' . $ticketId . ' (Web Form)</p>'
        . '<p><strong>From:</strong> ' . htmlspecialchars($name, ENT_QUOTES, 'UTF-8') . ' &lt;' . htmlspecialchars($email, ENT_QUOTES, 'UTF-8') . '&gt;</p>'
        . '<p><strong>Subject:</strong> ' . htmlspecialchars($subject, ENT_QUOTES, 'UTF-8') . '</p>'
        . '<p><strong>Message:</strong><br />' . nl2br(htmlspecialchars($message, ENT_QUOTES, 'UTF-8')) . '</p>'
        . '<p><strong>Client IP:</strong> ' . htmlspecialchars($clientIp, ENT_QUOTES, 'UTF-8') . '</p>';
    $fwdRes = sb_send_smtp_mail('support@silentbrowser.silentbot.online', 'Support Intake', "[Ticket #{$ticketId}] {$subject}", $forwardHtml, $email);

    $ticketSaved = false;
    if ($pdo instanceof PDO) {
        try {
            $tStmt = $pdo->prepare(
                'INSERT INTO `silent_browser_support_tickets`
                 (`ticket_id`, `source`, `webhook_event_id`, `sender_email`, `sender_name`, `recipient_email`, `subject`, `message_body`, `original_message_id`, `status`, `autoreply_sent`)
                 VALUES (?, "web_form", NULL, ?, ?, "support@silentbrowser.silentbot.online", ?, ?, NULL, ?, ?)'
            );
            $tStmt->execute([
                $ticketId,
                $email,
                $name,
                $subject,
                $message,
                $autoReplyRes['ok'] ? 'replied' : 'open',
                $autoReplyRes['ok'] ? 1 : 0,
            ]);
            $ticketSaved = true;

            $audit = $pdo->prepare("INSERT INTO silent_browser_audit_logs (user_id, event_type, platform, ip_address, details_json) VALUES (NULL, 'support.inquiry_created', 'web', ?, ?)");
            $audit->execute([$clientIp, json_encode([
                'ticket_id' => $ticketId,
                'source' => 'web_form',
                'email' => $email,
                'autoreply_ok' => $autoReplyRes['ok'],
                'ticket_saved' => $ticketSaved,
            ])]);
        } catch (Throwable $e) {
            error_log('[SilentBrowser API] Support ticket insert failed: ' . $e->getMessage());
        }
    }

    echo json_encode([
        'ok' => true,
        'status' => 'success',
        'ticket_created' => $ticketSaved,
        'ticket_id' => $ticketId,
        'source' => 'web_form',
        'smtp_status' => $autoReplyRes['ok'] ? 'sent' : 'failed',
        'smtp_error' => $autoReplyRes['ok'] ? null : ($autoReplyRes['error'] ?? null),
        'forward_status' => $fwdRes['ok'] ? 'sent' : 'failed',
        'message' => "Ticket #{$ticketId} logged! An automated confirmation email has been sent to {$email}.",
    ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
    exit;
}

// 13. TICKETS INSPECTOR (Token-protected GET /api.php?action=tickets)
if ($action === 'tickets') {
    if (!sb_verify_admin_token($adminToken)) {
        http_response_code(401);
        echo json_encode([
            'ok' => false,
            'status' => 'unauthorized',
            'error' => 'Valid Bearer token or X-Admin-Token header required.',
        ]);
        exit;
    }

    if (!$pdo instanceof PDO) {
        http_response_code(503);
        echo json_encode(['ok' => false, 'error' => 'Database connection unavailable.']);
        exit;
    }

    $limit = max(1, min(100, (int)($_GET['limit'] ?? 25)));
    $offset = max(0, (int)($_GET['offset'] ?? 0));
    $sourceFilter = strtolower(trim((string)($_GET['source'] ?? '')));

    $whereSql = '';
    $params = [];
    if (in_array($sourceFilter, ['web_form', 'inbound_email'], true)) {
        $whereSql = 'WHERE `source` = :source';
        $params[':source'] = $sourceFilter;
    }

    $countStmt = $pdo->prepare("SELECT COUNT(*) FROM `silent_browser_support_tickets` {$whereSql}");
    foreach ($params as $k => $v) {
        $countStmt->bindValue($k, $v, PDO::PARAM_STR);
    }
    $countStmt->execute();
    $totalRows = (int)$countStmt->fetchColumn();

    $sql = "SELECT `id`, `ticket_id`, `source`, `webhook_event_id`, `sender_email`, `sender_name`, `recipient_email`, `subject`, `status`, `autoreply_sent`, `created_at`
            FROM `silent_browser_support_tickets` {$whereSql}
            ORDER BY `id` DESC LIMIT :limit OFFSET :offset";
    $stmt = $pdo->prepare($sql);
    foreach ($params as $k => $v) {
        $stmt->bindValue($k, $v, PDO::PARAM_STR);
    }
    $stmt->bindValue(':limit', $limit, PDO::PARAM_INT);
    $stmt->bindValue(':offset', $offset, PDO::PARAM_INT);
    $stmt->execute();

    $tickets = [];
    foreach ($stmt->fetchAll() as $row) {
        $row['id'] = (int)$row['id'];
        $row['autoreply_sent'] = (bool)$row['autoreply_sent'];
        $tickets[] = $row;
    }

    echo json_encode([
        'ok' => true,
        'table' => 'silent_browser_support_tickets',
        'total_rows' => $totalRows,
        'limit' => $limit,
        'offset' => $offset,
        'returned' => count($tickets),
        'tickets' => $tickets,
    ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
    exit;
}

// 14. ANALYTICS TRACK
if ($action === 'analytics_track') {
    $rawInput = file_get_contents('php://input');
    $body = is_string($rawInput) && $rawInput !== '' ? json_decode($rawInput, true) : [];
    $dnt = (string)($_SERVER['HTTP_DNT'] ?? '');
    $gpc = (string)($_SERVER['HTTP_SEC_GPC'] ?? '');
    if ($dnt === '1' || $gpc === '1') {
        echo json_encode([
            'ok' => true,
            'tracked' => false,
            'reason' => 'Respected DNT / Sec-GPC privacy signal.',
        ]);
        exit;
    }

    $eventName = substr(preg_replace('/[^a-zA-Z0-9_.-]/', '', (string)($body['event'] ?? '')), 0, 64);
    if ($eventName === '') {
        http_response_code(400);
        echo json_encode(['ok' => false, 'error' => 'Valid event name is required.']);
        exit;
    }

    $meta = is_array($body['meta'] ?? null) ? $body['meta'] : [];
    $safeMeta = [
        'section' => substr((string)($meta['section'] ?? ''), 0, 32),
        'page' => (int)($meta['page'] ?? 0),
        'path' => substr((string)($meta['path'] ?? '/'), 0, 200),
        'referrer_host' => substr((string)($meta['referrer_host'] ?? ''), 0, 120),
    ];

    if ($pdo instanceof PDO) {
        try {
            $payload = json_encode($safeMeta, JSON_UNESCAPED_SLASHES);
            $stmt = $pdo->prepare(
                "INSERT INTO silent_browser_audit_logs (user_id, event_type, platform, ip_address, details_json) VALUES (NULL, ?, ?, ?, ?)"
            );
            $stmt->execute(['analytics.' . $eventName, 'web', $clientIp, $payload]);
        } catch (Throwable) {}
    }

    echo json_encode([
        'ok' => true,
        'tracked' => $pdo instanceof PDO,
        'event' => $eventName,
    ]);
    exit;
}

// 15. NETWORK CHECK
if ($action === 'network_check') {
    $geo = filter_var($clientIp, FILTER_VALIDATE_IP, FILTER_FLAG_NO_PRIV_RANGE | FILTER_FLAG_NO_RES_RANGE)
        ? sb_http_get_json('https://ipapi.co/' . rawurlencode($clientIp) . '/json/', 4)
        : null;

    echo json_encode([
        'ok' => true,
        'detected_ip' => $clientIp,
        'country' => is_array($geo) ? ($geo['country_name'] ?? null) : null,
        'city' => is_array($geo) ? ($geo['city'] ?? null) : null,
        'org' => is_array($geo) ? ($geo['org'] ?? null) : null,
        'headers' => [
            'dnt' => $_SERVER['HTTP_DNT'] ?? null,
            'sec_gpc' => $_SERVER['HTTP_SEC_GPC'] ?? null,
            'user_agent' => $_SERVER['HTTP_USER_AGENT'] ?? null,
        ],
        'dnt_header' => ($_SERVER['HTTP_DNT'] ?? '') === '1',
        'gpc_header' => ($_SERVER['HTTP_SEC_GPC'] ?? '') === '1',
        'tls_active' => (!empty($_SERVER['HTTPS']) && $_SERVER['HTTPS'] !== 'off') || (($_SERVER['HTTP_X_FORWARDED_PROTO'] ?? '') === 'https'),
        'server_time_utc' => gmdate('Y-m-d H:i:s') . ' UTC',
        'timestamp' => gmdate('c'),
    ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
    exit;
}

// 16. FEEDS
$rawSection = strtolower(trim((string)($_GET['section'] ?? $_GET['category'] ?? 'all')));
$section = match ($rawSection) {
    'tech', 'tech_news', 'latest_news', 'latest-tech-news', 'news' => 'news',
    'gh', 'trending_github', 'repos', 'github' => 'github',
    'highlight', 'web_highlights', 'highlights' => 'highlights',
    default => $rawSection,
};
$page = max(1, min(MAX_FEED_PAGES, (int)($_GET['page'] ?? 1)));
$perPage = max(1, min(24, (int)($_GET['per_page'] ?? 6)));
$forceRefresh = (string)($_GET['refresh'] ?? '0') === '1';

$bundle = sb_get_feed_bundle($pdo, $forceRefresh);
$allSections = $bundle['sections'];
$newsCount = count($allSections['news'] ?? []);
$githubCount = count($allSections['github'] ?? []);
$highlightsCount = count($allSections['highlights'] ?? []);
$updatedUtc = $bundle['updated_utc'] ?? (gmdate('Y-m-d H:i:s') . ' UTC');

if ($section === 'all') {
    $newsPage = max(1, min(MAX_FEED_PAGES, (int)($_GET['news_page'] ?? $_GET['tech_page'] ?? $page)));
    $ghPage = max(1, min(MAX_FEED_PAGES, (int)($_GET['github_page'] ?? $page)));
    $hlPage = max(1, min(MAX_FEED_PAGES, (int)($_GET['highlights_page'] ?? $page)));

    $newsPaginated = sb_paginate($allSections['news'] ?? [], $newsPage, $perPage);
    $ghPaginated = sb_paginate($allSections['github'] ?? [], $ghPage, $perPage);
    $hlPaginated = sb_paginate($allSections['highlights'] ?? [], $hlPage, $perPage);

    echo json_encode([
        'ok' => true,
        'status' => (!empty($newsPaginated['items']) && !empty($ghPaginated['items']) && !empty($hlPaginated['items'])) ? 'live' : 'degraded',
        'generated_at' => $bundle['generated_at'],
        'updated_utc' => $updatedUtc,
        'from_cache' => $bundle['from_cache'],
        'cache_age_sec' => $bundle['cache_age_sec'],
        'auto_refresh_sec' => FEED_CACHE_TTL_SEC,
        'news_count' => $newsCount,
        'tech_count' => $newsCount,
        'github_count' => $githubCount,
        'highlights_count' => $highlightsCount,
        'sections' => [
            'news' => $newsPaginated,
            'tech' => $newsPaginated,
            'github' => $ghPaginated,
            'highlights' => $hlPaginated,
        ],
    ], JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
    exit;
}

if (!isset($allSections[$section])) {
    http_response_code(400);
    echo json_encode([
        'ok' => false,
        'error' => 'Invalid section. Use all, news, tech, github, or highlights.',
    ]);
    exit;
}

$paginated = sb_paginate($allSections[$section], $page, $perPage);
echo json_encode([
    'ok' => true,
    'status' => !empty($paginated['items']) ? 'live' : 'empty',
    'section' => $rawSection,
    'resolved_section' => $section,
    'generated_at' => $bundle['generated_at'],
    'updated_utc' => $updatedUtc,
    'from_cache' => $bundle['from_cache'],
    'cache_age_sec' => $bundle['cache_age_sec'],
    'auto_refresh_sec' => FEED_CACHE_TTL_SEC,
    'news_count' => $newsCount,
    'tech_count' => $newsCount,
    'github_count' => $githubCount,
    'highlights_count' => $highlightsCount,
    'page' => $paginated['page'],
    'per_page' => $paginated['per_page'],
    'total_items' => $paginated['total_items'],
    'total_pages' => $paginated['total_pages'],
    'has_more' => $paginated['has_more'],
    'items' => $paginated['items'],
], JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
