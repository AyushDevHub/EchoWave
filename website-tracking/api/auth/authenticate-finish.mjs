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
  const challengeMatch = cookies.match(/webauthn_auth_challenge=([^;]+)/);
  const expectedChallenge = challengeMatch ? challengeMatch[1] : null;

  if (!expectedChallenge) {
    res.status(400).json({ error: 'missing authentication challenge' });
    return;
  }

  let verification;
  try {
    verification = await verifyAuthenticationResponse({
      response: req.body,
      expectedChallenge,
      expectedOrigin: ORIGIN,
      expectedRPID: RP_ID,
      requireUserVerification: false,
    });
  } catch (err) {
    console.error('WebAuthn verification failed:', err.message);
    res.status(400).json({ error: 'biometric verification failed' });
    return;
  }

  const { credentialID, newCounter } = verification;
  const credIdBuf = Buffer.from(credentialID).toString('base64url');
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
    `webauthn_auth_challenge=; HttpOnly; Secure; SameSite=Strict; Path=/api/auth/authenticate-finish; Max-Age=0`
  );

  res.setHeader(
    'Set-Cookie',
    `${COOKIE_NAME}=${sessionId}; HttpOnly; Secure; SameSite=Strict; Path=/; Max-Age=${24 * 60 * 60}`
  );

  res.status(200).json({ ok: true });
}
