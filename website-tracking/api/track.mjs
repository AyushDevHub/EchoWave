import { neon } from '@neondatabase/serverless';

const sql = neon(process.env.DATABASE_URL);

async function rateLimit(key, limit, windowMinutes) {
  const now = new Date();
  const windowStart = new Date(now.getTime() - windowMinutes * 60 * 1000);
  await sql`DELETE FROM rate_limits WHERE window_start < ${windowStart.toISOString()}`;
  const row = await sql`SELECT count FROM rate_limits WHERE key = ${key}`;
  const current = Number(row[0]?.count || 0);
  if (current >= limit) return false;
  if (row[0]) {
    await sql`UPDATE rate_limits SET count = count + 1 WHERE key = ${key}`;
  } else {
    await sql`INSERT INTO rate_limits (key, count, window_start) VALUES (${key}, 1, ${now.toISOString()})`;
  }
  return true;
}

export default async function handler(req, res) {
  // CORS headers for cross-origin tracking from main site
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'POST, OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type');

  if (req.method === 'OPTIONS') {
    res.status(200).end();
    return;
  }

  if (req.method !== 'POST') {
    res.status(405).json({ error: 'method not allowed' });
    return;
  }

  const ip = req.headers['x-forwarded-for'] || req.socket?.remoteAddress || 'unknown';
  const ok = await rateLimit(`track:${ip}`, 120, 60);
  if (!ok) {
    res.status(429).json({ error: 'too many requests' });
    return;
  }

  const { visitorId, eventType, page, referrer } = req.body || {};
  if (!visitorId || !eventType) {
    res.status(400).json({ error: 'missing data' });
    return;
  }

  try {
    await sql`
      INSERT INTO events (visitor_id, event_type, page, referrer, created_at)
      VALUES (${visitorId}, ${eventType}, ${page || null}, ${referrer || null}, NOW())
    `;
    res.status(200).json({ ok: true });
  } catch (err) {
    console.error('track error:', err);
    res.status(500).json({ error: 'database error' });
  }
}
