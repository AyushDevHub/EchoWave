import { neon } from '@neondatabase/serverless';
import crypto from 'crypto';
import {
  generateRegistrationOptions,
  verifyRegistrationResponse,
} from '@simplewebauthn/server';

const sql = neon(process.env.DATABASE_URL);

const RP_ID = process.env.WEBAUTHN_RP_ID;
const RP_NAME = process.env.WEBAUTHN_RP_NAME || 'EchoWave Dashboard';
const ORIGIN = process.env.WEBAUTHN_ORIGIN;

if (!RP_ID || !ORIGIN) {
  throw new Error('Set WEBAUTHN_RP_ID and WEBAUTHN_ORIGIN env vars');
}

export default async function handler(req, res) {
  if (req.method === 'GET') {
    const userId = 'admin';
    const userName = 'admin';

    const options = await generateRegistrationOptions({
      rpName: RP_NAME,
      rpId: RP_ID,
      origin: ORIGIN,
      user: {
        id: Buffer.from(userId).toString('base64url'),
        name: userName,
        displayName: 'EchoWave Admin',
      },
      attestationType: 'none',
      authenticatorSelection: {
        authenticatorAttachment: 'platform',
        residentKey: 'preferred',
        requireResidentKey: false,
        userVerification: 'preferred',
      },
    });

    res.setHeader(
      'Set-Cookie',
      `webauthn_reg_challenge=${options.challenge}; HttpOnly; Secure; SameSite=Strict; Path=/api/auth/register; Max-Age=300`
    );

    return res.status(200).json(options);
  }

  if (req.method === 'POST') {
    const cookies = req.headers.cookie || '';
    const challengeMatch = cookies.match(/webauthn_reg_challenge=([^;]+)/);
    const expectedChallenge = challengeMatch ? challengeMatch[1] : null;

    if (!expectedChallenge) {
      return res.status(400).json({ error: 'missing registration challenge' });
    }

    let registrationResponse;
    try {
      registrationResponse = await verifyRegistrationResponse({
        response: req.body,
        expectedChallenge,
        expectedOrigin: ORIGIN,
        expectedRPID: RP_ID,
        requireUserVerification: false,
      });
    } catch (err) {
      console.error('WebAuthn registration verification failed:', err.message);
      return res.status(400).json({ error: 'registration verification failed' });
    }

    const { credentialID, credentialPublicKey, counter } = registrationResponse;
    const credentialIdBuf = Buffer.from(credentialID).toString('base64url');
    const publicKeyBuf = Buffer.from(credentialPublicKey).toString('base64url');

    await sql`
      INSERT INTO credentials (id, credential_id, public_key, counter, transports, user_id)
      VALUES (${crypto.randomUUID()}, ${credentialIdBuf}, ${publicKeyBuf}, ${counter}, ${req.body.response.transports || null}, 'admin')
      ON CONFLICT (credential_id) DO UPDATE SET
        public_key = EXCLUDED.public_key,
        counter = EXCLUDED.counter,
        transports = EXCLUDED.transports;
    `;

    res.setHeader(
      'Set-Cookie',
      `webauthn_reg_challenge=; HttpOnly; Secure; SameSite=Strict; Path=/api/auth/register; Max-Age=0`
    );

    return res.status(200).json({ ok: true, message: 'biometric registered' });
  }

  res.status(405).json({ error: 'method not allowed' });
}
