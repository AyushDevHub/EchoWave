import { neon } from '@neondatabase/serverless';
import { parse } from 'cookie';

const sql = neon(process.env.DATABASE_URL);

export default async function handler(req, res) {
  const cookies = parse(req.headers.cookie || '');
  const sessionId = cookies[process.env.SESSION_COOKIE_NAME || 'ew_session'];

  if (sessionId) {
    await sql`DELETE FROM sessions WHERE id = ${sessionId}`;
  }

  res.setHeader(
    'Set-Cookie',
    `${process.env.SESSION_COOKIE_NAME || 'ew_session'}=; HttpOnly; Secure; SameSite=Strict; Path=/; Max-Age=0`
  );

  res.status(200).json({ ok: true });
}
