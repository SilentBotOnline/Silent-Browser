<?php
declare(strict_types=1);

ini_set('display_errors', '0');
ini_set('log_errors', '1');
error_reporting(E_ALL);

header('Content-Type: application/json; charset=utf-8');
header('X-Content-Type-Options: nosniff');
header('X-Frame-Options: DENY');
header('Referrer-Policy: no-referrer');
header('Cache-Control: no-store, no-cache, must-revalidate, max-age=0');

const SUPPORT_INBOX_EMAIL = 'support@silentbrowser.silentbot.online';
const PORTAL_BASE_URL = 'https://browser.silentbot.online';

$method = strtoupper($_SERVER['REQUEST_METHOD'] ?? 'GET');
if ($method === 'OPTIONS') {
    header('Allow: GET, HEAD, POST, OPTIONS');
    http_response_code(204);
    exit;
}

function sb_wh_load_env(string $path): array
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

$env = [];
foreach ([__DIR__ . '/.env', dirname(__DIR__) . '/.env', dirname(__DIR__, 2) . '/.env'] as $candidate) {
    $loaded = sb_wh_load_env($candidate);
    if (!empty($loaded)) {
        $env = array_merge($loaded, $env);
    }
}

function sb_wh_env(array $env, array $keys, string $default = ''): string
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

$webhookSecret = sb_wh_env($env, ['HOSTINGER_WEBHOOK_SECRET', 'WEBHOOK_SECRET'], '');
$adminToken = sb_wh_env($env, ['WEBHOOK_ADMIN_TOKEN'], $webhookSecret);
$portalUrl = rtrim(sb_wh_env($env, ['SILENT_PORTAL_URL', 'APP_URL'], PORTAL_BASE_URL), '/') . '/';

$dbHost = sb_wh_env($env, ['DB_HOST', 'SILENT_DB_HOST'], 'localhost');
$dbPort = (int)sb_wh_env($env, ['DB_PORT', 'SILENT_DB_PORT'], '3306');
$dbName = sb_wh_env($env, ['DB_NAME', 'SILENT_DB_NAME'], '');
$dbUser = sb_wh_env($env, ['DB_USER', 'SILENT_DB_USER'], '');
$dbPass = sb_wh_env($env, ['DB_PASS', 'SILENT_DB_PASS'], '');

$smtpHost = sb_wh_env($env, ['SMTP_HOST', 'SILENT_SMTP_HOST'], 'smtp.hostinger.com');
$smtpPort = (int)sb_wh_env($env, ['SMTP_PORT', 'SILENT_SMTP_PORT'], '465');
$smtpUser = sb_wh_env($env, ['SMTP_USER', 'SILENT_SMTP_USER'], SUPPORT_INBOX_EMAIL);
$smtpPass = sb_wh_env($env, ['SMTP_PASS', 'SILENT_SMTP_PASS'], '');

function sb_wh_client_ip(): string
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

function sb_wh_rate_limit(string $bucket, string $identifier, int $maxHits, int $windowSec): bool
{
    $safeBucket = preg_replace('/[^a-zA-Z0-9_-]/', '', $bucket);
    $hash = hash('sha256', $safeBucket . ':' . strtolower(trim($identifier)));
    $file = sys_get_temp_dir() . '/sb_wh_rl_' . $hash . '.json';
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
    if ($allowed) {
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

function sb_wh_pdo(string $host, int $port, string $name, string $user, string $pass): ?PDO
{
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

        $pdo->exec("CREATE TABLE IF NOT EXISTS `silent_browser_email_webhooks` (
            `id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
            `event_id` VARCHAR(128) NOT NULL,
            `event_type` VARCHAR(80) NOT NULL DEFAULT 'unknown',
            `sender` VARCHAR(255) NULL DEFAULT NULL,
            `recipient` VARCHAR(255) NULL DEFAULT NULL,
            `subject` VARCHAR(500) NULL DEFAULT NULL,
            `message_id` VARCHAR(255) NULL DEFAULT NULL,
            `signature_verified` TINYINT(1) NOT NULL DEFAULT 0,
            `ip_address` VARCHAR(45) NOT NULL DEFAULT '0.0.0.0',
            `headers_json` LONGTEXT NULL,
            `payload_json` LONGTEXT NOT NULL,
            `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
            PRIMARY KEY (`id`),
            UNIQUE KEY `uk_wh_event_id` (`event_id`),
            KEY `idx_wh_event_type` (`event_type`),
            KEY `idx_wh_recipient` (`recipient`),
            KEY `idx_wh_created_at` (`created_at`)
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

        return $pdo;
    } catch (Throwable $e) {
        error_log('[SilentBrowser Webhook] DB error: ' . $e->getMessage());
        return null;
    }
}

function sb_wh_collect_headers(): array
{
    $headers = [];
    foreach ($_SERVER as $k => $v) {
        if (str_starts_with($k, 'HTTP_')) {
            $name = str_replace('_', '-', strtolower(substr($k, 5)));
            $headers[$name] = (string)$v;
        }
    }
    if (empty($headers['authorization']) && !empty($_SERVER['REDIRECT_HTTP_AUTHORIZATION'])) {
        $headers['authorization'] = (string)$_SERVER['REDIRECT_HTTP_AUTHORIZATION'];
    }
    if (isset($_SERVER['CONTENT_TYPE'])) {
        $headers['content-type'] = (string)$_SERVER['CONTENT_TYPE'];
    }
    return $headers;
}

function sb_wh_verify_admin_token(array $headers, string $expectedToken): bool
{
    if ($expectedToken === '') {
        return false;
    }

    $candidates = [
        $headers['x-admin-token'] ?? '',
        $headers['x-webhook-key'] ?? '',
        $headers['x-api-key'] ?? '',
    ];

    $auth = $headers['authorization'] ?? '';
    if (stripos($auth, 'Bearer ') === 0) {
        $candidates[] = trim(substr($auth, 7));
    } elseif ($auth !== '') {
        $candidates[] = trim($auth);
    }

    foreach ($candidates as $candidate) {
        $clean = trim((string)$candidate);
        if ($clean !== '' && hash_equals($expectedToken, $clean)) {
            return true;
        }
    }

    return false;
}

function sb_wh_verify_request(string $rawBody, array $headers, string $secret): bool
{
    if ($secret === '') {
        return false;
    }

    $directCandidates = [
        $headers['x-webhook-key'] ?? '',
        $headers['x-webhook-secret'] ?? '',
        $headers['x-hostinger-webhook-key'] ?? '',
        $headers['x-api-key'] ?? '',
    ];
    $auth = $headers['authorization'] ?? '';
    if (stripos($auth, 'Bearer ') === 0) {
        $directCandidates[] = trim(substr($auth, 7));
    } elseif ($auth !== '') {
        $directCandidates[] = trim($auth);
    }

    foreach ($directCandidates as $candidate) {
        $clean = trim((string)$candidate);
        if ($clean !== '' && hash_equals($secret, $clean)) {
            return true;
        }
    }

    $expectedHex = hash_hmac('sha256', $rawBody, $secret);
    $expectedB64 = base64_encode(hash_hmac('sha256', $rawBody, $secret, true));

    $sigHeaders = [
        $headers['x-webhook-signature'] ?? '',
        $headers['x-hostinger-signature'] ?? '',
        $headers['x-signature'] ?? '',
        $headers['x-hub-signature-256'] ?? '',
        $headers['webhook-signature'] ?? '',
    ];

    foreach ($sigHeaders as $sigRaw) {
        $sig = trim((string)$sigRaw);
        if ($sig === '') {
            continue;
        }

        if (str_contains($sig, 'v1=')) {
            $parts = [];
            foreach (explode(',', $sig) as $chunk) {
                $kv = explode('=', trim($chunk), 2);
                if (count($kv) === 2) {
                    $parts[trim($kv[0])] = trim($kv[1]);
                }
            }
            if (!empty($parts['v1'])) {
                if (hash_equals($expectedHex, strtolower($parts['v1']))) {
                    return true;
                }
                if (!empty($parts['t'])) {
                    $signedPayload = $parts['t'] . '.' . $rawBody;
                    $tsHex = hash_hmac('sha256', $signedPayload, $secret);
                    if (hash_equals($tsHex, strtolower($parts['v1']))) {
                        return true;
                    }
                }
            }
        }

        $stripped = preg_replace('/^sha256=/i', '', $sig);
        if (
            hash_equals($expectedHex, strtolower($stripped)) ||
            hash_equals($expectedB64, $stripped)
        ) {
            return true;
        }
    }

    return false;
}

function sb_wh_parse_mailbox(mixed $raw): array
{
    if (is_array($raw)) {
        if (isset($raw['email']) || isset($raw['address'])) {
            $email = strtolower(trim((string)($raw['email'] ?? $raw['address'] ?? '')));
            $name = trim((string)($raw['name'] ?? ''));
            return ['email' => $email, 'name' => $name];
        }
        $first = reset($raw);
        if ($first !== false) {
            return sb_wh_parse_mailbox($first);
        }
        return ['email' => '', 'name' => ''];
    }

    if (!is_string($raw) || trim($raw) === '') {
        return ['email' => '', 'name' => ''];
    }

    $str = trim($raw);
    if (preg_match('/^(.*?)\s*<([^<>@\s]+@[^<>@\s]+)>$/', $str, $m)) {
        $name = trim($m[1], " \t\n\r\0\x0B\"'");
        $email = strtolower(trim($m[2]));
        return ['email' => $email, 'name' => $name];
    }

    if (preg_match('/([a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\.[a-zA-Z]{2,})/', $str, $m)) {
        return ['email' => strtolower(trim($m[1])), 'name' => ''];
    }

    return ['email' => '', 'name' => ''];
}

function sb_wh_extract_all_recipients(mixed ...$sources): array
{
    $emails = [];
    foreach ($sources as $src) {
        if ($src === null || $src === '') {
            continue;
        }
        if (is_array($src)) {
            if (isset($src['email']) || isset($src['address'])) {
                $parsed = sb_wh_parse_mailbox($src);
                if ($parsed['email'] !== '') {
                    $emails[$parsed['email']] = true;
                }
            } else {
                foreach ($src as $entry) {
                    $parsed = sb_wh_parse_mailbox($entry);
                    if ($parsed['email'] !== '') {
                        $emails[$parsed['email']] = true;
                    }
                }
            }
        } elseif (is_string($src)) {
            foreach (explode(',', $src) as $part) {
                $parsed = sb_wh_parse_mailbox($part);
                if ($parsed['email'] !== '') {
                    $emails[$parsed['email']] = true;
                }
            }
        }
    }
    return array_keys($emails);
}

/**
 * Pure PHP SSL/STARTTLS SMTP sender with diagnostic error reporting
 */
function sb_wh_send_smtp_mail(
    string $to,
    string $toName,
    string $subject,
    string $htmlBody,
    ?string $inReplyTo = null
): array {
    global $smtpHost, $smtpPort, $smtpUser, $smtpPass;

    if ($smtpHost === '' || $smtpUser === '' || $smtpPass === '') {
        error_log('[SilentBrowser Webhook] Missing SMTP credentials in .env');
        return ['ok' => false, 'error' => 'SMTP credentials missing in .env'];
    }

    $safeTo = str_replace(["\r", "\n", '<', '>'], '', trim($to));
    $safeToName = str_replace(["\r", "\n"], '', trim($toName));
    $safeSubject = str_replace(["\r", "\n"], '', trim($subject));
    $safeFromEmail = str_replace(["\r", "\n", '<', '>'], '', trim($smtpUser));

    if (!filter_var($safeTo, FILTER_VALIDATE_EMAIL)) {
        return ['ok' => false, 'error' => 'Invalid recipient email address'];
    }

    $cleanHost = preg_replace('/^[a-z]+:\/\//i', '', $smtpHost);
    $socketTarget = ($smtpPort === 465 ? 'ssl://' : 'tcp://') . "{$cleanHost}:{$smtpPort}";
    $fromName = 'Silent Bot LLC Support';

    $ctx = stream_context_create([
        'ssl' => [
            'verify_peer' => true,
            'verify_peer_name' => true,
            'allow_self_signed' => false,
        ],
    ]);

    $fp = @stream_socket_client($socketTarget, $errno, $errstr, 12, STREAM_CLIENT_CONNECT, $ctx);
    if (!$fp) {
        error_log("[SilentBrowser Webhook SMTP] Connect failed: {$errstr} ({$errno})");
        return ['ok' => false, 'error' => "SMTP connect failed ({$errno}): {$errstr}"];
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
        return ['ok' => false, 'error' => 'SMTP greeting error: ' . $greeting];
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
        return ['ok' => false, 'error' => 'SMTP AUTH handshake failed: ' . $auth];
    }

    $uResp = $send(base64_encode($safeFromEmail));
    if (!str_starts_with($uResp, '334')) {
        fclose($fp);
        return ['ok' => false, 'error' => 'SMTP username rejected: ' . $uResp];
    }

    $pResp = $send(base64_encode($smtpPass));
    if (!str_starts_with($pResp, '235')) {
        fclose($fp);
        error_log('[SilentBrowser Webhook SMTP] Auth failed: ' . $pResp);
        return ['ok' => false, 'error' => 'SMTP authentication failed (verify mailbox password & SMTP access in hPanel): ' . $pResp];
    }

    $mf = $send("MAIL FROM:<{$safeFromEmail}>");
    if (!str_starts_with($mf, '250')) {
        fclose($fp);
        return ['ok' => false, 'error' => 'MAIL FROM rejected: ' . $mf];
    }

    $rcpt = $send("RCPT TO:<{$safeTo}>");
    if (!str_starts_with($rcpt, '250') && !str_starts_with($rcpt, '251')) {
        fclose($fp);
        return ['ok' => false, 'error' => 'RCPT TO rejected by mail server: ' . $rcpt];
    }

    $dResp = $send('DATA');
    if (!str_starts_with($dResp, '354')) {
        fclose($fp);
        return ['ok' => false, 'error' => 'DATA stage rejected: ' . $dResp];
    }

    $headers = [
        'From: =?UTF-8?B?' . base64_encode($fromName) . "?= <{$safeFromEmail}>",
        'To: =?UTF-8?B?' . base64_encode($safeToName) . "?= <{$safeTo}>",
        'Subject: =?UTF-8?B?' . base64_encode($safeSubject) . '?=',
        'Date: ' . date('r'),
        'MIME-Version: 1.0',
        'Content-Type: text/html; charset=UTF-8',
        'Content-Transfer-Encoding: base64',
        'Auto-Submitted: auto-replied',
        'X-Auto-Response-Suppress: All',
        'X-Mailer: SilentBrowser-SupportDesk/2.4',
    ];

    if ($inReplyTo !== null && trim($inReplyTo) !== '') {
        $cleanMsgId = '<' . trim(str_replace(["\r", "\n", '<', '>'], '', $inReplyTo)) . '>';
        $headers[] = 'In-Reply-To: ' . $cleanMsgId;
        $headers[] = 'References: ' . $cleanMsgId;
    }

    $payload = implode("\r\n", $headers) . "\r\n\r\n" . chunk_split(base64_encode($htmlBody)) . "\r\n.\r\n";
    fwrite($fp, $payload);
    $sendResp = $read();

    $send('QUIT');
    fclose($fp);

    if (!str_starts_with($sendResp, '250')) {
        return ['ok' => false, 'error' => 'SMTP message delivery rejected: ' . $sendResp];
    }

    return ['ok' => true, 'smtp_response' => $sendResp];
}

function sb_wh_render_ticket_autoreply(string $name, string $subject, string $excerpt, string $ticketId): string
{
    global $portalUrl;
    $portalDisplay = preg_replace('#^https?://#', '', rtrim($portalUrl, '/'));
    $title = "Auto-Reply: Ticket #{$ticketId} Received";
    $safeName = htmlspecialchars($name !== '' ? $name : 'Silent Browser User', ENT_QUOTES, 'UTF-8');
    $safeSub = htmlspecialchars($subject !== '' ? $subject : 'Support Inquiry', ENT_QUOTES, 'UTF-8');
    $safeBody = nl2br(htmlspecialchars(mb_substr(trim($excerpt), 0, 1200), ENT_QUOTES, 'UTF-8'));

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
                SILENT BROWSER SUPPORT · AUTOMATED TICKET
              </span>
              <h1 style="margin:0; font-size:22px; font-weight:700; color:#ffffff; letter-spacing:-0.4px;">
                {$title}
              </h1>
            </td>
          </tr>
          <tr>
            <td style="padding:32px; font-size:15px; line-height:1.6; color:#e2e8f0;">
              <p style="margin-top:0;">Hello {$safeName},</p>
              <p>Thank you for emailing <strong>Silent Bot LLC</strong> Support! Your message has been automatically converted into <strong>Support Ticket #{$ticketId}</strong> and assigned to our engineering team.</p>

              <div style="background-color:#0f172a; border-left:4px solid #08783A; padding:14px 18px; border-radius:0 8px 8px 0; margin:18px 0; font-size:13px;">
                <strong style="display:block; color:#10b981; margin-bottom:6px;">Subject: {$safeSub}</strong>
                <div style="color:#cbd5e1;">{$safeBody}</div>
              </div>

              <table role="presentation" width="100%" cellpadding="8" cellspacing="0" border="0" style="background:#0f172a; border-radius:8px; font-size:13px; margin-bottom:20px; border:1px solid #334155;">
                <tr style="border-bottom:1px solid #334155;"><td style="color:#10b981; font-weight:700; width:165px;">Ticket Reference</td><td style="font-family:monospace; color:#ffffff;">#{$ticketId}</td></tr>
                <tr style="border-bottom:1px solid #334155;"><td style="color:#10b981; font-weight:700;">Response SLA</td><td>Within 24 business hours</td></tr>
                <tr style="border-bottom:1px solid #334155;"><td style="color:#10b981; font-weight:700;">Latest Releases</td><td>Android v0.8.0 (Build 9) &amp; Windows x64 v0.0.8</td></tr>
                <tr><td style="color:#10b981; font-weight:700;">Portal &amp; Docs</td><td><a href="{$portalUrl}" style="color:#10b981; text-decoration:none;">{$portalDisplay}</a></td></tr>
              </table>

              <p style="margin:0; font-size:13px; color:#94a3b8;">To add details, reply directly to this thread keeping <strong>[#{$ticketId}]</strong> in the subject line.</p>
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

function sb_wh_should_auto_ticket(
    string $eventType,
    string $senderEmail,
    array $recipients,
    string $subject,
    array $mailHeaders
): array {
    $ev = strtolower(trim($eventType));
    $blockedEvents = ['bounced', 'bounce', 'dropped', 'deferred', 'delivered', 'opened', 'clicked', 'spam', 'unsubscribed', 'complained'];
    foreach ($blockedEvents as $bad) {
        if (str_contains($ev, $bad)) {
            return ['eligible' => false, 'reason' => 'non_inbound_event_type'];
        }
    }

    if (!in_array(SUPPORT_INBOX_EMAIL, $recipients, true)) {
        return ['eligible' => false, 'reason' => 'recipient_not_support_inbox'];
    }

    if ($senderEmail === '' || !filter_var($senderEmail, FILTER_VALIDATE_EMAIL)) {
        return ['eligible' => false, 'reason' => 'invalid_sender_email'];
    }

    if ($senderEmail === SUPPORT_INBOX_EMAIL || str_ends_with($senderEmail, '@silentbot.online')) {
        return ['eligible' => false, 'reason' => 'internal_or_self_sender'];
    }
    if (preg_match('/^(mailer-daemon|postmaster|no-?reply|donotreply|bounce|auto-?reply)@/i', $senderEmail)) {
        return ['eligible' => false, 'reason' => 'system_automated_sender'];
    }

    $normalizedHeaders = [];
    foreach ($mailHeaders as $hk => $hv) {
        if (is_string($hk) && (is_string($hv) || is_numeric($hv))) {
            $normalizedHeaders[strtolower(trim($hk))] = strtolower(trim((string)$hv));
        }
    }
    if (isset($normalizedHeaders['auto-submitted']) && $normalizedHeaders['auto-submitted'] !== 'no') {
        return ['eligible' => false, 'reason' => 'auto_submitted_header'];
    }
    if (isset($normalizedHeaders['precedence']) && preg_match('/\b(bulk|junk|list|auto_reply|auto-reply)\b/', $normalizedHeaders['precedence'])) {
        return ['eligible' => false, 'reason' => 'bulk_or_autoreply_precedence'];
    }

    if (preg_match('/\[#SB-[A-F0-9]{8}\]|Auto-Reply:\s*Ticket\s*#|Out of Office|Automatic reply|Undelivered Mail|Delivery Status Notification/i', $subject)) {
        return ['eligible' => false, 'reason' => 'existing_ticket_or_autoreply_subject'];
    }

    if (!sb_wh_rate_limit('support_inbound_sender', $senderEmail, 3, 3600)) {
        return ['eligible' => false, 'reason' => 'sender_hourly_rate_limit'];
    }

    return ['eligible' => true, 'reason' => 'ok'];
}

function sb_wh_log_audit(PDO $pdo, string $eventType, string $clientIp, array $details): void
{
    $json = json_encode($details, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
    try {
        $stmt = $pdo->prepare(
            "INSERT INTO `silent_browser_audit_logs` (`user_id`, `event_type`, `platform`, `ip_address`, `details_json`)
             VALUES (NULL, ?, 'webhook', ?, ?)"
        );
        $stmt->execute([$eventType, $clientIp, $json]);
    } catch (Throwable) {
        try {
            $fallback = $pdo->prepare(
                "INSERT INTO `silent_browser_audit_logs` (`user_id`, `event_type`, `platform`, `ip_address`, `details_json`)
                 VALUES (NULL, ?, 'api', ?, ?)"
            );
            $fallback->execute([$eventType, $clientIp, $json]);
        } catch (Throwable) {}
    }
}

$headers = sb_wh_collect_headers();
$clientIp = sb_wh_client_ip();

// ---------------------------------------------------------------------------
// GET & HEAD: Health Check, SMTP Test, Webhook Logs & Support Tickets
// ---------------------------------------------------------------------------
if ($method === 'GET' || $method === 'HEAD') {
    $action = strtolower(trim((string)($_GET['action'] ?? (isset($_GET['inspect']) ? 'logs' : 'status'))));

    if ($method === 'HEAD' || $action === 'status') {
        $pdo = sb_wh_pdo($dbHost, $dbPort, $dbName, $dbUser, $dbPass);
        http_response_code(200);
        if ($method === 'GET') {
            echo json_encode([
                'ok' => true,
                'service' => 'Silent Browser Hostinger Mail Webhook & Auto-Ticket Receiver',
                'endpoint' => 'https://browser.silentbot.online/webhooks',
                'support_inbox' => SUPPORT_INBOX_EMAIL,
                'auto_ticket_enabled' => true,
                'status' => 'ready',
                'secret_configured' => $webhookSecret !== '',
                'smtp_configured' => ($smtpHost !== '' && $smtpUser !== '' && $smtpPass !== ''),
                'database_connected' => $pdo instanceof PDO,
                'timestamp' => gmdate('c'),
            ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
        }
        exit;
    }

    if (in_array($action, ['logs', 'list', 'inspect', 'recent', 'tickets', 'smtp_test'], true)) {
        if (!sb_wh_verify_admin_token($headers, $adminToken)) {
            error_log('[SilentBrowser Webhook] Unauthorized GET inspection attempt from IP ' . $clientIp);
            http_response_code(401);
            echo json_encode([
                'ok' => false,
                'status' => 'unauthorized',
                'error' => 'Valid Bearer token or X-Admin-Token header required.',
            ]);
            exit;
        }

        // Token-protected SMTP diagnostic test (?action=smtp_test&to=real@domain.com)
        if ($action === 'smtp_test') {
            $to = strtolower(trim((string)($_GET['to'] ?? '')));
            if (!filter_var($to, FILTER_VALIDATE_EMAIL)) {
                http_response_code(400);
                echo json_encode([
                    'ok' => false,
                    'error' => 'Provide a valid external recipient via &to=yourname@gmail.com',
                ]);
                exit;
            }
            $testId = 'SB-TEST-' . strtoupper(substr(bin2hex(random_bytes(2)), 0, 4));
            $html = sb_wh_render_ticket_autoreply('Silent Browser Admin', 'SMTP Production Relay Verification', 'Direct SMTP relay test from browser.silentbot.online/webhooks.', $testId);
            $res = sb_wh_send_smtp_mail($to, 'Silent Browser Admin', "Silent Bot LLC SMTP Verification [#{$testId}]", $html);

            http_response_code($res['ok'] ? 200 : 502);
            echo json_encode([
                'ok' => $res['ok'],
                'smtp_host' => $smtpHost,
                'smtp_port' => $smtpPort,
                'smtp_user' => $smtpUser,
                'recipient' => $to,
                'result' => $res,
                'timestamp' => gmdate('c'),
            ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES);
            exit;
        }

        $pdo = sb_wh_pdo($dbHost, $dbPort, $dbName, $dbUser, $dbPass);
        if (!$pdo instanceof PDO) {
            http_response_code(503);
            echo json_encode(['ok' => false, 'status' => 'error', 'error' => 'Database connection unavailable.']);
            exit;
        }

        try {
            $limit = max(1, min(100, (int)($_GET['limit'] ?? 25)));
            $offset = max(0, (int)($_GET['offset'] ?? 0));

            if ($action === 'tickets') {
                $totalTickets = (int)$pdo->query('SELECT COUNT(*) FROM `silent_browser_support_tickets`')->fetchColumn();
                $stmt = $pdo->prepare(
                    'SELECT `id`, `ticket_id`, `source`, `webhook_event_id`, `sender_email`, `sender_name`, `recipient_email`, `subject`, `status`, `autoreply_sent`, `created_at`
                     FROM `silent_browser_support_tickets`
                     ORDER BY `id` DESC LIMIT :limit OFFSET :offset'
                );
                $stmt->bindValue(':limit', $limit, PDO::PARAM_INT);
                $stmt->bindValue(':offset', $offset, PDO::PARAM_INT);
                $stmt->execute();

                $tickets = [];
                foreach ($stmt->fetchAll() as $t) {
                    $t['id'] = (int)$t['id'];
                    $t['autoreply_sent'] = (bool)$t['autoreply_sent'];
                    $tickets[] = $t;
                }

                echo json_encode([
                    'ok' => true,
                    'table' => 'silent_browser_support_tickets',
                    'total_rows' => $totalTickets,
                    'limit' => $limit,
                    'offset' => $offset,
                    'returned' => count($tickets),
                    'tickets' => $tickets,
                ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
                exit;
            }

            if (isset($_GET['id']) && ctype_digit((string)$_GET['id'])) {
                $rowId = (int)$_GET['id'];
                $stmt = $pdo->prepare('SELECT * FROM `silent_browser_email_webhooks` WHERE `id` = :id LIMIT 1');
                $stmt->bindValue(':id', $rowId, PDO::PARAM_INT);
                $stmt->execute();
                $row = $stmt->fetch();

                if (!$row) {
                    http_response_code(404);
                    echo json_encode(['ok' => false, 'status' => 'not_found', 'error' => 'Webhook row not found.']);
                    exit;
                }

                $row['id'] = (int)$row['id'];
                $row['signature_verified'] = (bool)$row['signature_verified'];
                $row['headers'] = is_string($row['headers_json']) ? (json_decode($row['headers_json'], true) ?? $row['headers_json']) : null;
                $row['payload'] = is_string($row['payload_json']) ? (json_decode($row['payload_json'], true) ?? $row['payload_json']) : null;
                unset($row['headers_json'], $row['payload_json']);

                echo json_encode([
                    'ok' => true,
                    'row' => $row,
                ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
                exit;
            }

            $includePayload = ((string)($_GET['include_payload'] ?? '0')) === '1';
            $where = [];
            $params = [];

            $eventTypeFilter = trim((string)($_GET['event_type'] ?? ''));
            if ($eventTypeFilter !== '') {
                $where[] = '`event_type` = :event_type';
                $params[':event_type'] = substr($eventTypeFilter, 0, 80);
            }
            $recipientFilter = trim((string)($_GET['recipient'] ?? ''));
            if ($recipientFilter !== '') {
                $where[] = '`recipient` LIKE :recipient';
                $params[':recipient'] = '%' . substr($recipientFilter, 0, 250) . '%';
            }
            $senderFilter = trim((string)($_GET['sender'] ?? ''));
            if ($senderFilter !== '') {
                $where[] = '`sender` LIKE :sender';
                $params[':sender'] = '%' . substr($senderFilter, 0, 250) . '%';
            }

            $whereSql = !empty($where) ? ('WHERE ' . implode(' AND ', $where)) : '';

            $countStmt = $pdo->prepare("SELECT COUNT(*) FROM `silent_browser_email_webhooks` {$whereSql}");
            foreach ($params as $k => $v) {
                $countStmt->bindValue($k, $v, PDO::PARAM_STR);
            }
            $countStmt->execute();
            $totalRows = (int)$countStmt->fetchColumn();

            $columns = '`id`, `event_id`, `event_type`, `sender`, `recipient`, `subject`, `message_id`, `signature_verified`, `ip_address`, `created_at`';
            if ($includePayload) {
                $columns .= ', `payload_json`';
            }

            $sql = "SELECT {$columns} FROM `silent_browser_email_webhooks` {$whereSql} ORDER BY `id` DESC LIMIT :limit OFFSET :offset";
            $stmt = $pdo->prepare($sql);
            foreach ($params as $k => $v) {
                $stmt->bindValue($k, $v, PDO::PARAM_STR);
            }
            $stmt->bindValue(':limit', $limit, PDO::PARAM_INT);
            $stmt->bindValue(':offset', $offset, PDO::PARAM_INT);
            $stmt->execute();

            $rows = [];
            foreach ($stmt->fetchAll() as $r) {
                $r['id'] = (int)$r['id'];
                $r['signature_verified'] = (bool)$r['signature_verified'];
                if ($includePayload && array_key_exists('payload_json', $r)) {
                    $r['payload'] = is_string($r['payload_json']) ? (json_decode($r['payload_json'], true) ?? $r['payload_json']) : null;
                    unset($r['payload_json']);
                }
                $rows[] = $r;
            }

            echo json_encode([
                'ok' => true,
                'table' => 'silent_browser_email_webhooks',
                'total_rows' => $totalRows,
                'limit' => $limit,
                'offset' => $offset,
                'returned' => count($rows),
                'rows' => $rows,
            ], JSON_PRETTY_PRINT | JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
            exit;
        } catch (Throwable $e) {
            error_log('[SilentBrowser Webhook] GET query failed: ' . $e->getMessage());
            http_response_code(500);
            echo json_encode(['ok' => false, 'status' => 'error', 'error' => 'Unable to query records.']);
            exit;
        }
    }

    http_response_code(400);
    echo json_encode(['ok' => false, 'error' => 'Invalid GET action. Use status, logs, tickets, or smtp_test.']);
    exit;
}

// ---------------------------------------------------------------------------
// POST: Inbound Hostinger Mail Webhook Receiver & Auto-Ticket Handler
// ---------------------------------------------------------------------------
if ($method !== 'POST') {
    header('Allow: GET, HEAD, POST, OPTIONS');
    http_response_code(405);
    echo json_encode(['ok' => false, 'error' => 'Method Not Allowed']);
    exit;
}

$rawBody = file_get_contents('php://input');
if (!is_string($rawBody)) {
    $rawBody = '';
}

if (!sb_wh_verify_request($rawBody, $headers, $webhookSecret)) {
    error_log('[SilentBrowser Webhook] Unauthorized webhook request rejected from IP ' . $clientIp);
    http_response_code(401);
    echo json_encode([
        'ok' => false,
        'status' => 'unauthorized',
        'error' => 'Invalid or missing webhook signature/key',
    ]);
    exit;
}

$payload = $rawBody !== '' ? json_decode($rawBody, true) : [];
if (!is_array($payload)) {
    $payload = ['raw' => $rawBody];
}

$data = is_array($payload['data'] ?? null) ? $payload['data'] : $payload;

$eventType = substr((string)($payload['event'] ?? $payload['type'] ?? $payload['event_type'] ?? 'mail.event'), 0, 80);
$rawEventId = (string)($payload['id'] ?? $payload['event_id'] ?? $payload['uuid'] ?? $data['id'] ?? '');
$eventId = $rawEventId !== ''
    ? substr(preg_replace('/[^a-zA-Z0-9_.:-]/', '', $rawEventId), 0, 128)
    : 'wh-' . hash('sha256', $rawBody . '|' . microtime(true));

$senderParsed = sb_wh_parse_mailbox($data['from'] ?? $data['sender'] ?? $payload['from'] ?? null);
$senderEmail = $senderParsed['email'];
$senderName = $senderParsed['name'] !== ''
    ? substr($senderParsed['name'], 0, 160)
    : ($senderEmail !== '' ? explode('@', $senderEmail)[0] : 'Silent Browser User');

$recipients = sb_wh_extract_all_recipients(
    $data['to'] ?? null,
    $data['recipient'] ?? null,
    $data['recipients'] ?? null,
    $data['delivered_to'] ?? null,
    $payload['to'] ?? null,
    $payload['recipient'] ?? null
);
$primaryRecipient = $recipients[0] ?? null;

$subject = trim((string)($data['subject'] ?? $payload['subject'] ?? 'Support Inquiry'));
if ($subject === '') {
    $subject = 'Support Inquiry';
}
$subject = mb_substr($subject, 0, 500);

$messageId = (string)($data['message_id'] ?? $data['messageId'] ?? $payload['message_id'] ?? '');
$messageId = $messageId !== '' ? substr($messageId, 0, 255) : null;

$rawTextBody = (string)($data['text'] ?? $data['plain'] ?? $data['body_plain'] ?? $data['text_body'] ?? $data['body'] ?? $data['snippet'] ?? '');
if ($rawTextBody === '' && !empty($data['html']) && is_string($data['html'])) {
    $rawTextBody = trim(html_entity_decode(strip_tags($data['html']), ENT_QUOTES | ENT_HTML5, 'UTF-8'));
}
if ($rawTextBody === '') {
    $rawTextBody = '(No plain-text message body included in webhook payload)';
}
$messageBody = mb_substr(trim($rawTextBody), 0, 8000);

$mailHeaders = is_array($data['headers'] ?? null) ? $data['headers'] : [];

$pdo = sb_wh_pdo($dbHost, $dbPort, $dbName, $dbUser, $dbPass);
$stored = false;
$isDuplicateEvent = false;
$ticketCreated = false;
$ticketId = null;
$autoreplyStatus = 'skipped';
$autoreplyError = null;
$skipReason = null;

if ($pdo instanceof PDO) {
    try {
        $stmt = $pdo->prepare(
            'INSERT IGNORE INTO `silent_browser_email_webhooks`
             (`event_id`, `event_type`, `sender`, `recipient`, `subject`, `message_id`, `signature_verified`, `ip_address`, `headers_json`, `payload_json`)
             VALUES (?, ?, ?, ?, ?, ?, 1, ?, ?, ?)'
        );
        $stmt->execute([
            $eventId,
            $eventType,
            $senderEmail !== '' ? $senderEmail : null,
            $primaryRecipient,
            $subject,
            $messageId,
            $clientIp,
            json_encode($headers, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE),
            json_encode($payload, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE),
        ]);
        $stored = true;
        $isDuplicateEvent = ($stmt->rowCount() === 0);

        sb_wh_log_audit(
            $pdo,
            'mail.webhook.' . preg_replace('/[^a-zA-Z0-9_.-]/', '_', $eventType),
            $clientIp,
            [
                'event_id' => $eventId,
                'sender' => $senderEmail,
                'recipient' => $primaryRecipient,
                'subject' => $subject,
                'duplicate' => $isDuplicateEvent,
            ]
        );
    } catch (Throwable $e) {
        error_log('[SilentBrowser Webhook] Webhook insert failed: ' . $e->getMessage());
    }
}

if ($isDuplicateEvent) {
    $skipReason = 'duplicate_event_id';
} else {
    $eligibility = sb_wh_should_auto_ticket($eventType, $senderEmail, $recipients, $subject, $mailHeaders);
    if (!$eligibility['eligible']) {
        $skipReason = $eligibility['reason'];
    } else {
        $ticketId = 'SB-' . strtoupper(substr(bin2hex(random_bytes(4)), 0, 8));
        $replySubject = "Re: {$subject} [Auto-Reply: Ticket #{$ticketId}]";
        $replyHtml = sb_wh_render_ticket_autoreply($senderName, $subject, $messageBody, $ticketId);

        $smtpRes = sb_wh_send_smtp_mail($senderEmail, $senderName, $replySubject, $replyHtml, $messageId);
        $autoreplyStatus = $smtpRes['ok'] ? 'sent' : 'failed';
        if (!$smtpRes['ok']) {
            $autoreplyError = $smtpRes['error'] ?? 'Unknown SMTP error';
        }

        if ($pdo instanceof PDO) {
            try {
                $tStmt = $pdo->prepare(
                    'INSERT INTO `silent_browser_support_tickets`
                     (`ticket_id`, `source`, `webhook_event_id`, `sender_email`, `sender_name`, `recipient_email`, `subject`, `message_body`, `original_message_id`, `status`, `autoreply_sent`)
                     VALUES (?, "inbound_email", ?, ?, ?, ?, ?, ?, ?, ?, ?)'
                );
                $tStmt->execute([
                    $ticketId,
                    $eventId,
                    $senderEmail,
                    $senderName,
                    SUPPORT_INBOX_EMAIL,
                    $subject,
                    $messageBody,
                    $messageId,
                    $smtpRes['ok'] ? 'replied' : 'open',
                    $smtpRes['ok'] ? 1 : 0,
                ]);
                $ticketCreated = true;

                sb_wh_log_audit(
                    $pdo,
                    'support.inbound_email_ticket',
                    $clientIp,
                    [
                        'ticket_id' => $ticketId,
                        'event_id' => $eventId,
                        'sender' => $senderEmail,
                        'subject' => $subject,
                        'autoreply_ok' => $smtpRes['ok'],
                        'autoreply_error' => $autoreplyError,
                    ]
                );
            } catch (Throwable $e) {
                error_log('[SilentBrowser Webhook] Ticket insert failed: ' . $e->getMessage());
            }
        }
    }
}

http_response_code(200);
echo json_encode([
    'ok' => true,
    'received' => true,
    'event_id' => $eventId,
    'event_type' => $eventType,
    'stored' => $stored,
    'ticket_created' => $ticketCreated,
    'ticket_id' => $ticketId,
    'autoreply_status' => $autoreplyStatus,
    'autoreply_error' => $autoreplyError,
    'skip_reason' => $skipReason,
    'timestamp' => gmdate('c'),
], JSON_UNESCAPED_SLASHES);
