import { neon } from '@neondatabase/serverless';
import crypto from 'crypto';
import { verifyAuthenticationResponse } from '@simplewebauthn/server';
import { parse } from 'cookie';

const sql = neon(process.env.DATABASE_URL);

const RP_ID = process.env.WEBAUTHN_RP_ID;
const ORIGIN = process.env.WEBAUTHN_ORIGIN;
const COOKIE_NAME = process.env.SESSION_COOKIE_NAME || 'ew_session';

export default async function handler(req, res) {
  if (req.method !== 'POST') {
    res.status(405).json({ error: 'method not allowed' });
    return;
  }

  const cookies = parse(req.headers.cookie || '');
  const expectedChallenge = cookies.webauthn_auth_challenge || null;

  if (!expectedChallenge) {
    res.status(400).json({ error: 'missing authentication challenge' });
    return;
  }

  let verification;
  const credentialId = req.body?.id || req.body?.rawId;
  const rows = await sql`
    SELECT credential_id, public_key, counter, transports
    FROM credentials
    WHERE user_id = 'admin' AND credential_id = ${credentialId}
  `;
  const row = rows[0];
  if (!row) {
    res.status(401).json({ error: 'unknown biometric credential' });
    return;
  }

  try {
    verification = await verifyAuthenticationResponse({
      response: req.body,
      expectedChallenge,
      expectedOrigin: ORIGIN,
      expectedRPID: RP_ID,
      authenticator: {
        credentialID: Buffer.from(row.credential_id, 'base64url'),
        credentialPublicKey: Buffer.from(row.public_key, 'base64url'),
        counter: row.counter,
        transports: row.transports ? JSON.parse(row.transports) : undefined,
      },
      requireUserVerification: false,
    });
  } catch (err) {
    console.error('WebAuthn verification failed:', err.message);
    res.status(400).json({ error: 'biometric verification failed' });
    return;
  }

  const { verified, authenticationInfo } = verification;
  if (!verified || !authenticationInfo) {
    res.status(401).json({ error: 'biometric verification failed' });
    return;
  }
  const { credentialID, newCounter } = authenticationInfo;
  const credIdBuf = typeof credentialID === 'string'
    ? credentialID
    : Buffer.from(credentialID).toString('base64url');
  await sql`
    UPDATE credentials
    SET counter = ${newCounter}
    WHERE credential_id = ${credIdBuf} AND user_id = 'admin'
  `;

  const sessionId = crypto.randomBytes(32).toString('hex');
  const expiresAt = new Date(Date.now() + 24 * 60 * 60 * 1000);

  await sql`
    INSERT INTO sessions (id, user_id, expires_at)
    VALUES (${sessionId}, 'admin', ${expiresAt.toISOString()})
  `;

  res.setHeader(
    'Set-Cookie',
    [
      'webauthn_auth_challenge=; HttpOnly; Secure; SameSite=Strict; Path=/api/auth/authenticate-finish; Max-Age=0',
      `${COOKIE_NAME}=${sessionId}; HttpOnly; Secure; SameSite=Strict; Path=/; Max-Age=${24 * 60 * 60}`,
    ]
  );

  res.status(200).json({ ok: true });
}
