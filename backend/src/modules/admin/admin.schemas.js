const { z } = require('zod');

const ROLES = ['citizen', 'volunteer', 'admin'];

const uuidParams = z.object({
  id: z.uuid('Resource id must be a valid UUID'),
});

const listUsersQuery = z.object({
  role: z.enum(ROLES).optional(),
  is_approved: z
    .enum(['true', 'false'])
    .transform((v) => v === 'true')
    .optional(),
  limit: z.coerce.number().int().min(1).max(100).default(50),
  offset: z.coerce.number().int().min(0).default(0),
});

const updateUserBody = z
  .object({
    is_approved: z.boolean().optional(),
    role: z.enum(ROLES).optional(),
  })
  .refine((b) => b.is_approved !== undefined || b.role !== undefined, {
    message: 'Provide at least one of: is_approved, role',
  });

const flagReportBody = z.object({
  is_flagged: z.boolean().default(true),
  note: z.string().trim().max(500).nullable().optional(),
});

const updatePriorityBody = z.object({
  priority_score: z.number().int().min(0).max(100),
  note: z.string().trim().max(500).nullable().optional(),
});

module.exports = {
  uuidParams,
  listUsersQuery,
  updateUserBody,
  flagReportBody,
  updatePriorityBody,
};
