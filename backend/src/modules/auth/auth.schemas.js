const { z } = require('zod');

const email = z.string().trim().toLowerCase().max(255).pipe(z.email('Invalid email address'));
const password = z.string().min(8, 'Password must be at least 8 characters').max(72, 'Password must be at most 72 characters');
const name = z.string().trim().min(2).max(100);
const phone = z
  .string()
  .trim()
  .regex(/^\+?[0-9][0-9 -]{6,19}$/, 'Invalid phone number')
  .nullable();

const registerBody = z.object({
  name,
  email,
  phone: phone.optional(),
  password,
  role: z.enum(['citizen', 'volunteer']).default('citizen'),
});

const loginBody = z.object({
  email,
  password: z.string().min(1).max(72),
});

const refreshBody = z.object({
  refresh_token: z.string().min(32).max(512),
});

module.exports = { email, password, name, phone, registerBody, loginBody, refreshBody };
