<?php
/**
 * Silent Browser - Multi-Engine Intelligent Search Gateway
 * Publisher: Silent Bot LLC | Production: https://browser.silentbot.online/
 */
header('Content-Type: application/json; charset=utf-8');
header('X-Content-Type-Options: nosniff');
header('Referrer-Policy: no-referrer');

$portalUrl = getenv('SILENT_PORTAL_URL') ?: (getenv('APP_URL') ?: 'https://browser.silentbot.online/');
$query = substr(trim(str_replace(["\r", "\n"], '', (string)($_GET['q'] ?? ''))), 0, 512);
$engine = strtolower(trim((string)($_GET['engine'] ?? 'silent')));
if ($engine === 'silent_stealth') {
    $engine = 'silent';
}

function isDirectWebAddress(string $input): bool {
    if ($input === '' || preg_match('/\s/', $input)) {
        return false;
    }
    $lower = strtolower($input);
    if (str_starts_with($lower, 'http://') || str_starts_with($lower, 'https://')) {
        return true;
    }
    if ($lower === 'localhost' || str_starts_with($lower, 'localhost:') || str_starts_with($lower, 'localhost/')) {
        return true;
    }
    if (preg_match('/^(\d{1,3}\.){3}\d{1,3}(:\d+)?(\/.*)?$/', $input)) {
        return true;
    }
    $hostPort = explode('/', $input, 2)[0];
    $host = strtolower(explode(':', $hostPort, 2)[0]);
    if (str_contains($host, '.')) {
        $tld = substr($host, strrpos($host, '.') + 1);
        if (strlen($tld) >= 2 && ctype_alpha($tld) && preg_match('/^[a-z0-9.-]+$/', $host)) {
            return true;
        }
    }
    return false;
}

function normalizeDirectUrl(string $input): string {
    $lower = strtolower($input);
    if (str_starts_with($lower, 'http://') || str_starts_with($lower, 'https://')) {
        return $input;
    }
    $isLocal = $lower === 'localhost' || str_starts_with($lower, 'localhost:') || str_starts_with($lower, 'localhost/')
        || preg_match('/^(\d{1,3}\.){3}\d{1,3}/', $lower);
    return ($isLocal ? 'http://' : 'https://') . $input;
}

function containsAnyKeyword(string $normalized, array $keywords): bool {
    foreach ($keywords as $kw) {
        if (str_contains($kw, ' ') || str_contains($kw, '-')) {
            if (str_contains($normalized, $kw)) {
                return true;
            }
        } else {
            if (preg_match('/(^|[^a-z0-9])' . preg_quote($kw, '/') . '([^a-z0-9]|$)/', $normalized)) {
                return true;
            }
        }
    }
    return false;
}

function resolveSilentSearchRoute(string $rawQuery): array {
    $trimmed = trim($rawQuery);
    if (isDirectWebAddress($trimmed)) {
        return [
            'routed_engine' => 'direct',
            'routed_engine_name' => 'Direct Address',
            'target_url' => normalizeDirectUrl($trimmed),
            'reason' => 'Direct URL / Domain',
        ];
    }

    $normalized = strtolower(preg_replace('/\s+/', ' ', $trimmed));
    $encoded = urlencode($trimmed);

    $devKeywords = [
        'github', 'kotlin', 'android', 'gradle', 'php', 'mysql', 'javascript', 'typescript',
        'python', 'rust', 'docker', 'linux', 'api', 'json', 'regex', 'error', 'exception',
        'stacktrace', 'npm', 'ssh'
    ];
    if (containsAnyKeyword($normalized, $devKeywords)) {
        return [
            'routed_engine' => 'brave',
            'routed_engine_name' => 'Brave Search',
            'target_url' => "https://search.brave.com/search?q=" . $encoded,
            'reason' => 'Developer & Engineering Intent',
        ];
    }

    $privacyKeywords = [
        'privacy', 'security', 'encryption', 'vpn', 'tor', 'pgp', '2fa', 'password',
        'breach', 'malware', 'zero-day', 'legal', 'medical', 'health'
    ];
    if (containsAnyKeyword($normalized, $privacyKeywords)) {
        return [
            'routed_engine' => 'startpage',
            'routed_engine_name' => 'Startpage',
            'target_url' => "https://www.startpage.com/sp/search?query=" . $encoded,
            'reason' => 'Privacy, Cybersecurity & Sensitive Intent',
        ];
    }

    $realtimeKeywords = [
        'near me', 'weather', 'forecast', 'map', 'directions', 'flight', 'hotel',
        'price', 'buy', 'score', 'live', 'stock', 'news today'
    ];
    if (containsAnyKeyword($normalized, $realtimeKeywords)) {
        return [
            'routed_engine' => 'google',
            'routed_engine_name' => 'Google',
            'target_url' => "https://www.google.com/search?q=" . $encoded,
            'reason' => 'Real-Time Local, Maps & Live Intent',
        ];
    }

    $mediaKeywords = [
        'image', 'images', 'wallpaper', '4k', 'png', 'svg', 'icon', 'logo', 'photo', 'video', 'gif'
    ];
    if (containsAnyKeyword($normalized, $mediaKeywords)) {
        return [
            'routed_engine' => 'bing',
            'routed_engine_name' => 'Bing',
            'target_url' => "https://www.bing.com/search?q=" . $encoded,
            'reason' => 'Visual & Media Intent',
        ];
    }

    $ecoKeywords = [
        'climate', 'solar', 'renewable', 'carbon', 'sustainability', 'eco', 'forest', 'wildlife'
    ];
    if (containsAnyKeyword($normalized, $ecoKeywords)) {
        return [
            'routed_engine' => 'ecosia',
            'routed_engine_name' => 'Ecosia',
            'target_url' => "https://www.ecosia.org/search?q=" . $encoded,
            'reason' => 'Environment & Climate Intent',
        ];
    }

    $indieKeywords = [
        'indie web', 'rss', 'federated', 'mastodon', 'self-hosted', 'decentralized'
    ];
    if (containsAnyKeyword($normalized, $indieKeywords)) {
        return [
            'routed_engine' => 'mojeek',
            'routed_engine_name' => 'Mojeek',
            'target_url' => "https://www.mojeek.com/search?q=" . $encoded,
            'reason' => 'Independent & Federated Web Intent',
        ];
    }

    return [
        'routed_engine' => 'duckduckgo',
        'routed_engine_name' => 'DuckDuckGo',
        'target_url' => "https://duckduckgo.com/?q=" . $encoded . "&kae=d&kp=-1",
        'reason' => 'General Knowledge (Silent Default)',
    ];
}

if ($query === '') {
    echo json_encode([
        'status' => 'idle',
        'app' => 'Silent Search Engine Gateway',
        'portal' => rtrim($portalUrl, '/') . '/',
        'version' => '0.0.8',
        'default_engine' => 'silent',
        'engines_supported' => ['silent', 'duckduckgo', 'brave', 'startpage', 'google', 'bing', 'ecosia', 'mojeek', 'yahoo'],
        'publisher' => 'Silent Bot LLC'
    ]);
    exit;
}

$mode = ($_GET['mode'] ?? 'redirect') === 'json' ? 'json' : 'redirect';
$encoded = urlencode($query);

$endpoints = [
    'duckduckgo' => ['name' => 'DuckDuckGo',   'url' => "https://duckduckgo.com/?q=" . $encoded],
    'brave'      => ['name' => 'Brave Search', 'url' => "https://search.brave.com/search?q=" . $encoded],
    'startpage'  => ['name' => 'Startpage',    'url' => "https://www.startpage.com/sp/search?query=" . $encoded],
    'mojeek'     => ['name' => 'Mojeek',       'url' => "https://www.mojeek.com/search?q=" . $encoded],
    'ecosia'     => ['name' => 'Ecosia',       'url' => "https://www.ecosia.org/search?q=" . $encoded],
    'google'     => ['name' => 'Google',       'url' => "https://www.google.com/search?q=" . $encoded],
    'bing'       => ['name' => 'Bing',         'url' => "https://www.bing.com/search?q=" . $encoded],
    'yahoo'      => ['name' => 'Yahoo Search', 'url' => "https://search.yahoo.com/search?p=" . $encoded],
];

if ($engine === 'silent' || !array_key_exists($engine, $endpoints)) {
    $safeEngine = 'silent';
    $route = resolveSilentSearchRoute($query);
    $targetUrl = $route['target_url'];
    $routedEngine = $route['routed_engine'];
    $routedEngineName = $route['routed_engine_name'];
    $reason = $route['reason'];
} else {
    $safeEngine = $engine;
    $routedEngine = $engine;
    $routedEngineName = $endpoints[$engine]['name'];
    $targetUrl = isDirectWebAddress($query) ? normalizeDirectUrl($query) : $endpoints[$engine]['url'];
    $reason = 'Manual Engine Override';
}

if ($mode === 'redirect') {
    header("Location: " . $targetUrl, true, 302);
    exit;
}

echo json_encode([
    'status' => 'success',
    'query' => $query,
    'engine' => $safeEngine,
    'routed_engine' => $routedEngine,
    'routed_engine_name' => $routedEngineName,
    'reason' => $reason,
    'target_url' => $targetUrl,
    'timestamp' => time()
]);
?>
