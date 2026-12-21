<?php
declare(strict_types=1);

/**
 * Silent Browser — Zero-Knowledge Ephemeral QR Sync Relay API
 * Stores and serves ONLY AES-256-GCM ciphertext envelopes (salt, IV, ct) with Burn-on-Read semantics.
 * Pairing codes and plaintext user data NEVER leave the client devices.
 */

ini_set('display_errors', '0');
ini_set('log_errors', '1');
error_reporting(E_ALL);

header_remove('X-Powered-By');
header('Content-Type: application/json; charset=utf-8');
header('X-Content-Type-Options: nosniff');
header('X-Frame-Options: DENY');
header('Referrer-Policy: no-referrer');
header('Permissions-Policy: geolocation=(), microphone=(), camera=()');
header('Strict-Transport-Security: max-age=31536000; includeSubDomains; preload');
header('Cache-Control: no-store, no-cache, must-revalidate, max-age=0');
header('Pragma: no-cache');

const QR_RELAY_MAX_CT_BYTES = 16384;
const QR_RELAY_MIN_TTL_SEC = 30;
const QR_RELAY_MAX_TTL_SEC = 900;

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
}
header('Access-Control-Allow-Methods: GET, POST, DELETE, OPTIONS');
header('Access-Control-Allow-Headers: Content-Type, Accept, X-Requested-With');

if (($_SERVER['REQUEST_METHOD'] ?? 'GET') === 'OPTIONS') {
    http_response_code(204);
    exit;
}

function qr_sync_respond(int $status, array $payload): void
{
    http_response_code($status);
    echo json_encode($payload, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
    exit;
}

function qr_sync_load_env(string $path): array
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

function qr_sync_env(array $env, array $keys, string $default = ''): string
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

function qr_sync_rate_limit(string $identifier, int $maxHits = 30, int $windowSec = 60): bool
{
    $hash = hash('sha256', 'qr_sync:' . strtolower(trim($identifier)));
    $file = sys_get_temp_dir() . '/sb_qrs_rl_' . $hash . '.json';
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

function qr_sync_get_pdo(array $env): ?PDO
{
    static $cached = null;
    static $attempted = false;
    if ($attempted) {
        return $cached;
    }
    $attempted = true;

    $dbHost = qr_sync_env($env, ['DB_HOST', 'SILENT_DB_HOST'], 'localhost');
    $dbPort = (int)qr_sync_env($env, ['DB_PORT', 'SILENT_DB_PORT'], '3306');
    $dbName = qr_sync_env($env, ['DB_NAME', 'SILENT_DB_NAME'], '');
    $dbUser = qr_sync_env($env, ['DB_USER', 'SILENT_DB_USER'], '');
    $dbPass = qr_sync_env($env, ['DB_PASS', 'SILENT_DB_PASS'], '');

    if ($dbName === '' || $dbUser === '') {
        return null;
    }

    try {
        $dsn = sprintf('mysql:host=%s;port=%d;dbname=%s;charset=utf8mb4', $dbHost, $dbPort, $dbName);
        $pdo = new PDO($dsn, $dbUser, $dbPass, [
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
            PDO::ATTR_EMULATE_PREPARES => false,
        ]);
        $pdo->exec(
            'CREATE TABLE IF NOT EXISTS `silent_browser_qr_sync_relay` (
                `session_id` VARCHAR(64) NOT NULL,
                `expires_at` BIGINT UNSIGNED NOT NULL,
                `salt_b64` VARCHAR(128) NOT NULL,
                `iv_b64` VARCHAR(64) NOT NULL,
                `ciphertext_b64` MEDIUMTEXT NOT NULL,
                `origin` VARCHAR(32) NOT NULL DEFAULT \'android\',
                `created_at` TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
                PRIMARY KEY (`session_id`),
                KEY `idx_qr_relay_expires` (`expires_at`)
            ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci'
        );
        $cached = $pdo;
        return $cached;
    } catch (\Throwable $e) {
        return null;
    }
}

function qr_sync_file_path(string $sessionId): string
{
    $dir = sys_get_temp_dir() . '/sb_qr_sync_relay';
    if (!is_dir($dir)) {
        @mkdir($dir, 0700, true);
    }
    return $dir . '/' . hash('sha256', $sessionId) . '.json';
}

function qr_sync_valid_session_id(string $id): bool
{
    return (bool)preg_match('/^[A-Za-z0-9_-]{8,64}$/', $id);
}

function qr_sync_valid_b64url(string $val, int $minLen, int $maxLen): bool
{
    $len = strlen($val);
    if ($len < $minLen || $len > $maxLen) {
        return false;
    }
    return (bool)preg_match('/^[A-Za-z0-9_-]+$/', $val);
}

$clientIp = (string)($_SERVER['HTTP_CF_CONNECTING_IP'] ?? $_SERVER['HTTP_X_FORWARDED_FOR'] ?? $_SERVER['REMOTE_ADDR'] ?? '0.0.0.0');
if (str_contains($clientIp, ',')) {
    $clientIp = trim(explode(',', $clientIp, 2)[0]);
}
if (!qr_sync_rate_limit($clientIp, 40, 60)) {
    qr_sync_respond(429, [
        'ok' => false,
        'error' => 'Rate limit exceeded. Wait a moment before retrying QR Sync.',
    ]);
}

$env = [];
foreach ([__DIR__ . '/.env', dirname(__DIR__) . '/.env', dirname(__DIR__, 2) . '/.env'] as $candidate) {
    $loaded = qr_sync_load_env($candidate);
    if (!empty($loaded)) {
        $env = array_merge($loaded, $env);
    }
}

$method = strtoupper((string)($_SERVER['REQUEST_METHOD'] ?? 'GET'));
$route = trim((string)($_GET['route'] ?? ''), '/');
$action = strtolower(trim((string)($_GET['action'] ?? '')));
$sessionIdParam = trim((string)($_GET['id'] ?? $_GET['sid'] ?? ''));

$bodyJson = null;
if ($method === 'POST') {
    $rawBody = file_get_contents('php://input');
    if (is_string($rawBody) && $rawBody !== '') {
        if (strlen($rawBody) > 32768) {
            qr_sync_respond(413, ['ok' => false, 'error' => 'Encrypted QR Sync envelope exceeds maximum allowed size.']);
        }
        $decoded = json_decode($rawBody, true);
        if (is_array($decoded)) {
            $bodyJson = $decoded;
        }
    }
}

if ($action === '') {
    if ($route === 'push' || ($method === 'POST' && $route === '')) {
        $action = strtolower(trim((string)($bodyJson['action'] ?? 'push')));
    } elseif ($route === 'pull') {
        $action = 'pull';
    } elseif ($route === 'burn') {
        $action = 'burn';
    } elseif ($route === 'status') {
        $action = 'status';
    } elseif ($route !== '' && qr_sync_valid_session_id($route)) {
        $sessionIdParam = $route;
        $action = $method === 'DELETE' ? 'burn' : 'pull';
    } elseif ($method === 'DELETE') {
        $action = 'burn';
    } elseif ($method === 'GET') {
        $action = 'pull';
    }
}

$pdo = qr_sync_get_pdo($env);
$now = time();

if ($action === 'status' && ($method === 'GET' || $method === 'POST')) {
    qr_sync_respond(200, [
        'ok' => true,
        'status' => 'online',
        'service' => 'silent_browser_qr_sync_relay',
        'zero_knowledge' => true,
        'burn_on_read' => true,
        'db_connected' => $pdo instanceof PDO,
        'max_ttl_sec' => QR_RELAY_MAX_TTL_SEC,
        'server_time' => $now,
    ]);
}

if ($action === 'push' && $method === 'POST') {
    if (!is_array($bodyJson)) {
        qr_sync_respond(400, ['ok' => false, 'error' => 'Invalid JSON payload.']);
    }

    // Security check: refuse any accidental plaintext or pairing secret field
    if (isset($bodyJson['pairingCode']) || isset($bodyJson['pairing_code']) || isset($bodyJson['bookmarks']) || isset($bodyJson['openTabs'])) {
        qr_sync_respond(400, ['ok' => false, 'error' => 'Plaintext data and pairing codes must never be sent to the relay.']);
    }

    $sid = trim((string)($bodyJson['sid'] ?? $bodyJson['session_id'] ?? $bodyJson['sessionId'] ?? ''));
    $expRaw = isset($bodyJson['exp']) ? (int)$bodyJson['exp'] : 0;
    $ttl = (int)($bodyJson['ttl'] ?? 300);
    $salt = trim((string)($bodyJson['salt'] ?? ''));
    $iv = trim((string)($bodyJson['iv'] ?? ''));
    $ct = trim((string)($bodyJson['ciphertext'] ?? $bodyJson['ct'] ?? ''));
    $originTag = preg_replace('/[^a-zA-Z0-9_-]/', '', (string)($bodyJson['origin'] ?? 'android'));
    if ($originTag === '') {
        $originTag = 'android';
    }

    if (!qr_sync_valid_session_id($sid)) {
        qr_sync_respond(400, ['ok' => false, 'error' => 'Invalid session identifier format.']);
    }
    if (!qr_sync_valid_b64url($salt, 10, 64) || !qr_sync_valid_b64url($iv, 12, 32) || !qr_sync_valid_b64url($ct, 16, QR_RELAY_MAX_CT_BYTES)) {
        qr_sync_respond(400, ['ok' => false, 'error' => 'Malformed encrypted envelope parameters.']);
    }

    $clampedTtl = max(QR_RELAY_MIN_TTL_SEC, min(QR_RELAY_MAX_TTL_SEC, $ttl));
    if ($expRaw > 0 && $expRaw <= $now) {
        qr_sync_respond(400, ['ok' => false, 'error' => 'Session expiration timestamp must be in the future.']);
    }
    $cappedExp = $expRaw > 0 ? min($expRaw, $now + $clampedTtl + 15) : ($now + $clampedTtl);

    if ($pdo instanceof PDO) {
        $pdo->prepare('DELETE FROM `silent_browser_qr_sync_relay` WHERE `expires_at` <= ?')->execute([$now]);
        $stmt = $pdo->prepare(
            'INSERT INTO `silent_browser_qr_sync_relay` (`session_id`, `expires_at`, `salt_b64`, `iv_b64`, `ciphertext_b64`, `origin`)
             VALUES (:sid, :exp, :salt, :iv, :ct, :origin)
             ON DUPLICATE KEY UPDATE
               `expires_at` = VALUES(`expires_at`),
               `salt_b64` = VALUES(`salt_b64`),
               `iv_b64` = VALUES(`iv_b64`),
               `ciphertext_b64` = VALUES(`ciphertext_b64`),
               `origin` = VALUES(`origin`)'
        );
        $stmt->execute([
            ':sid' => $sid,
            ':exp' => $cappedExp,
            ':salt' => $salt,
            ':iv' => $iv,
            ':ct' => $ct,
            ':origin' => substr($originTag, 0, 32),
        ]);
    } else {
        $path = qr_sync_file_path($sid);
        $fp = @fopen($path, 'c+');
        if (!$fp) {
            qr_sync_respond(500, ['ok' => false, 'error' => 'Unable to persist temporary encrypted envelope.']);
        }
        flock($fp, LOCK_EX);
        ftruncate($fp, 0);
        rewind($fp);
        fwrite($fp, json_encode([
            'session_id' => $sid,
            'exp' => $cappedExp,
            'salt' => $salt,
            'iv' => $iv,
            'ct' => $ct,
            'origin' => substr($originTag, 0, 32),
        ]));
        fflush($fp);
        flock($fp, LOCK_UN);
        fclose($fp);
    }

    qr_sync_respond(201, [
        'ok' => true,
        'sid' => $sid,
        'session_id' => $sid,
        'expires_at' => $cappedExp,
        'burn_on_read' => true,
    ]);
}

if ($action === 'pull' && ($method === 'GET' || $method === 'POST')) {
    $pullSid = $sessionIdParam;
    if ($pullSid === '' && is_array($bodyJson)) {
        $pullSid = trim((string)($bodyJson['sid'] ?? $bodyJson['session_id'] ?? $bodyJson['sessionId'] ?? ''));
    }
    if (!qr_sync_valid_session_id($pullSid)) {
        qr_sync_respond(400, ['ok' => false, 'error' => 'Invalid or missing session identifier.']);
    }

    $record = null;
    if ($pdo instanceof PDO) {
        $pdo->beginTransaction();
        try {
            $sel = $pdo->prepare(
                'SELECT `session_id`, `expires_at`, `salt_b64`, `iv_b64`, `ciphertext_b64`, `origin`
                 FROM `silent_browser_qr_sync_relay`
                 WHERE `session_id` = ?
                 FOR UPDATE'
            );
            $sel->execute([$pullSid]);
            $row = $sel->fetch();
            if ($row) {
                $del = $pdo->prepare('DELETE FROM `silent_browser_qr_sync_relay` WHERE `session_id` = ?');
                $del->execute([$pullSid]);
                $record = [
                    'session_id' => (string)$row['session_id'],
                    'exp' => (int)$row['expires_at'],
                    'salt' => (string)$row['salt_b64'],
                    'iv' => (string)$row['iv_b64'],
                    'ct' => (string)$row['ciphertext_b64'],
                    'origin' => (string)$row['origin'],
                ];
            }
            $pdo->commit();
        } catch (\Throwable $e) {
            if ($pdo->inTransaction()) {
                $pdo->rollBack();
            }
            qr_sync_respond(500, ['ok' => false, 'error' => 'Temporary relay lookup failed.']);
        }
    } else {
        $path = qr_sync_file_path($pullSid);
        if (is_file($path)) {
            $fp = @fopen($path, 'c+');
            if ($fp) {
                flock($fp, LOCK_EX);
                $raw = stream_get_contents($fp);
                if (is_string($raw) && $raw !== '') {
                    $decoded = json_decode($raw, true);
                    if (is_array($decoded)) {
                        $record = $decoded;
                    }
                }
                ftruncate($fp, 0);
                flock($fp, LOCK_UN);
                fclose($fp);
                @unlink($path);
            }
        }
    }

    if (!$record) {
        qr_sync_respond(404, [
            'ok' => false,
            'error' => 'QR sync session not found, expired, or already burned.',
        ]);
    }

    if ((int)($record['exp'] ?? 0) < $now) {
        qr_sync_respond(410, [
            'ok' => false,
            'error' => 'Temporary QR sync session has expired.',
        ]);
    }

    $envelope = [
        'sid' => (string)$record['session_id'],
        'session_id' => (string)$record['session_id'],
        'exp' => (int)$record['exp'],
        'salt' => (string)$record['salt'],
        'iv' => (string)$record['iv'],
        'ct' => (string)$record['ct'],
        'ciphertext' => (string)$record['ct'],
        'origin' => (string)($record['origin'] ?? 'android'),
    ];

    qr_sync_respond(200, [
        'ok' => true,
        'burned' => true,
        'session' => $envelope,
        'sid' => $envelope['sid'],
        'exp' => $envelope['exp'],
        'salt' => $envelope['salt'],
        'iv' => $envelope['iv'],
        'ciphertext' => $envelope['ciphertext'],
    ]);
}

if ($action === 'burn' && ($method === 'DELETE' || $method === 'POST')) {
    $sid = $sessionIdParam;
    if ($sid === '' && is_array($bodyJson)) {
        $sid = trim((string)($bodyJson['sid'] ?? $bodyJson['session_id'] ?? $bodyJson['sessionId'] ?? ''));
    }
    if (!qr_sync_valid_session_id($sid)) {
        qr_sync_respond(400, ['ok' => false, 'error' => 'Invalid session identifier.']);
    }

    if ($pdo instanceof PDO) {
        $pdo->prepare('DELETE FROM `silent_browser_qr_sync_relay` WHERE `session_id` = ?')->execute([$sid]);
    } else {
        $path = qr_sync_file_path($sid);
        if (is_file($path)) {
            @unlink($path);
        }
    }

    qr_sync_respond(200, [
        'ok' => true,
        'burned' => true,
        'sid' => $sid,
        'session_id' => $sid,
    ]);
}

qr_sync_respond(405, [
    'ok' => false,
    'error' => 'Unsupported QR Sync Relay action or HTTP method.',
]);
