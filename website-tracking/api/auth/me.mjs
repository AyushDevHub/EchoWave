import { neon } from '@neondatabase/serverless';
import { parse } from 'cookie';

const sql = neon(process.env.DATABASE_URL);

export default async function handler(req, res) {
  const cookies = parse(req.headers.cookie || '');
  const sessionId = cookies[process.env.SESSION_COOKIE_NAME || 'ew_session'];

  if (!sessionId) {
    res.status(401).json({ authenticated: false });
    return;
  }

  const row = await sql`SELECT * FROM sessions WHERE id = ${sessionId} AND expires_at > NOW()`;
  if (!row[0]) {
    res.status(401).json({ authenticated: false });
    return;
  }

  res.status(200).json({ authenticated: true, user: row[0].user_id });
}
