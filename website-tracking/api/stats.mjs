import { neon } from '@neondatabase/serverless';
import { parse } from 'cookie';

const sql = neon(process.env.DATABASE_URL);

async function getSession(req) {
  const cookies = parse(req.headers.cookie || '');
  const sessionId = cookies[process.env.SESSION_COOKIE_NAME || 'ew_session'];
  if (!sessionId) return null;
  const row = await sql`SELECT * FROM sessions WHERE id = ${sessionId} AND expires_at > NOW()`;
  return row[0] || null;
}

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
  const session = await getSession(req);
  if (!session) {
    res.status(401).json({ error: 'unauthorized' });
    return;
  }

  const ip = req.headers['x-forwarded-for'] || req.socket?.remoteAddress || 'unknown';
  const ok = await rateLimit(`stats:${ip}`, 30, 60);
  if (!ok) {
    res.status(429).json({ error: 'too many requests' });
    return;
  }

  try {
    const pageViews = await sql`SELECT COUNT(*)::int AS c FROM events WHERE event_type='page_view'`;
    const uniqueVisitors = await sql`SELECT COUNT(DISTINCT visitor_id)::int AS c FROM events WHERE event_type='page_view'`;
    const apkDownloads = await sql`SELECT COUNT(*)::int AS c FROM events WHERE event_type='apk_download'`;
    const uniqueDownloaders = await sql`SELECT COUNT(DISTINCT visitor_id)::int AS c FROM events WHERE event_type='apk_download'`;

    const daily = await sql`
      SELECT to_char(created_at::date, 'YYYY-MM-DD') AS date,
             COUNT(*) FILTER (WHERE event_type='page_view')::int AS page_views,
             COUNT(*) FILTER (WHERE event_type='apk_download')::int AS apk_downloads
      FROM events
      WHERE created_at >= NOW() - INTERVAL '7 days'
      GROUP BY 1
      ORDER BY 1
    `;

    const recent = await sql`
      SELECT id, visitor_id, event_type, page, referrer, created_at::text AS created_at
      FROM events
      ORDER BY created_at DESC
      LIMIT 20
    `;

    res.status(200).json({
      totals: {
        pageViews: pageViews[0].c,
        uniqueVisitors: uniqueVisitors[0].c,
        apkDownloads: apkDownloads[0].c,
        uniqueDownloaders: uniqueDownloaders[0].c,
      },
      daily,
      recent,
    });
  } catch (err) {
    console.error('stats error:', err);
    res.status(500).json({ error: 'database error' });
  }
}
