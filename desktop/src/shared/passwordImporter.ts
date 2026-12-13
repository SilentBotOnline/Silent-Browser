/**
 * Silent Browser - Password Importer Utility
 *
 * Parses browser credential exports from standard CSV (Chrome, Edge, Firefox)
 * and JSON formats, returning clean credential objects ready for AES-256-GCM vault storage.
 */

export interface ImportedCredential {
  origin: string;
  username: string;
  password: string;
  notes?: string;
}

/**
 * Parses raw file text (CSV or JSON) into structured credential records.
 */
export function parsePasswordFileContent(content: string, _filename = ''): ImportedCredential[] {
  const trimmed = content.trim();
  if (!trimmed) return [];

  // 1. Attempt JSON parsing if it looks like JSON
  if (trimmed.startsWith('[') || trimmed.startsWith('{')) {
    try {
      const parsed = JSON.parse(trimmed);
      const list = Array.isArray(parsed) ? parsed : [parsed];
      const results: ImportedCredential[] = [];
      for (const item of list) {
        if (!item || typeof item !== 'object') continue;
        const origin = String(
          item.origin || item.url || item.website || item.domain || item.name || ''
        ).trim();
        const username = String(item.username || item.user || item.email || item.login || '').trim();
        const password = String(item.password || item.pass || item.secret || '').trim();
        const notes = item.notes ? String(item.notes) : undefined;
        if (origin && username && password) {
          results.push({ origin, username, password, notes });
        }
      }
      return results;
    } catch {
      // Fallback to CSV parser if JSON parsing fails
    }
  }

  // 2. Parse CSV format
  const lines = trimmed.split(/\r?\n/).filter((l) => l.trim().length > 0);
  if (lines.length === 0) return [];

  function parseCsvLine(line: string): string[] {
    const result: string[] = [];
    let current = '';
    let inQuotes = false;
    for (let i = 0; i < line.length; i++) {
      const char = line[i];
      if (char === '"') {
        if (inQuotes && line[i + 1] === '"') {
          current += '"';
          i++;
        } else {
          inQuotes = !inQuotes;
        }
      } else if (char === ',' && !inQuotes) {
        result.push(current.trim());
        current = '';
      } else {
        current += char;
      }
    }
    result.push(current.trim());
    return result;
  }

  const headerCols = parseCsvLine(lines[0]).map((h) => h.toLowerCase().replace(/['"]/g, ''));

  let originIdx = headerCols.findIndex(
    (h) => h.includes('url') || h.includes('origin') || h.includes('domain') || h.includes('name')
  );
  let userIdx = headerCols.findIndex((h) => h.includes('user') || h.includes('email') || h.includes('login'));
  let passIdx = headerCols.findIndex((h) => h.includes('pass') || h.includes('secret'));

  let startIndex = 0;
  if (originIdx !== -1 && userIdx !== -1 && passIdx !== -1) {
    startIndex = 1; // Header row detected
  } else {
    // Default fallback column indices: [name, url, username, password] or [url, username, password]
    originIdx = headerCols.length > 3 ? 1 : 0;
    userIdx = headerCols.length > 3 ? 2 : 1;
    passIdx = headerCols.length > 3 ? 3 : 2;
  }

  const results: ImportedCredential[] = [];
  for (let i = startIndex; i < lines.length; i++) {
    const cols = parseCsvLine(lines[i]);
    if (cols.length < 2) continue;

    const origin = cols[originIdx] || cols[1] || cols[0] || '';
    const username = cols[userIdx] || cols[2] || cols[1] || '';
    const password = cols[passIdx] || cols[3] || cols[2] || '';

    const cleanOrigin = origin.replace(/^['"]|['"]$/g, '').trim();
    const cleanUser = username.replace(/^['"]|['"]$/g, '').trim();
    const cleanPass = password.replace(/^['"]|['"]$/g, '').trim();

    if (cleanOrigin && cleanUser && cleanPass) {
      results.push({
        origin: cleanOrigin,
        username: cleanUser,
        password: cleanPass,
      });
    }
  }

  return results;
}
