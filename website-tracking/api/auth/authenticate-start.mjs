import { neon } from '@neondatabase/serverless';
import { generateAuthenticationOptions } from '@simplewebauthn/server';

const sql = neon(process.env.DATABASE_URL);

const RP_ID = process.env.WEBAUTHN_RP_ID;
const ORIGIN = process.env.WEBAUTHN_ORIGIN;

if (!RP_ID || !ORIGIN) {
  throw new Error('Set WEBAUTHN_RP_ID and WEBAUTHN_ORIGIN env vars');
}

export default async function handler(req, res) {
  if (req.method !== 'GET') {
    res.status(405).json({ error: 'method not allowed' });
    return;
  }

  const rows = await sql`SELECT credential_id, public_key, counter, transports FROM credentials WHERE user_id = 'admin'`;
  if (!rows[0]) {
    res.status(404).json({ error: 'no biometric credential registered' });
    return;
  }

  const allowCredentials = rows.map((r) => ({
    id: r.credential_id,
    type: 'public-key',
    transports: r.transports ? JSON.parse(r.transports) : undefined,
  }));

  const options = await generateAuthenticationOptions({
    rpId: RP_ID,
    origin: ORIGIN,
    allowCredentials,
    userVerification: 'preferred',
  });

  res.setHeader(
    'Set-Cookie',
    `webauthn_auth_challenge=${options.challenge}; HttpOnly; Secure; SameSite=Strict; Path=/api/auth/authenticate-finish; Max-Age=300`
  );

  res.status(200).json(options);
}
