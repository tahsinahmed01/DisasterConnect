const { z } = require('zod');

const CATEGORIES = ['flood', 'fire', 'medical', 'road_blockage', 'missing_person', 'other'];
const REPORT_STATUSES = [
  'submitted',
  'under_review',
  'assigned',
  'in_progress',
  'resolved',
  'rejected',
  'flagged',
];

const createReportBody = z.object({
  client_uuid: z.uuid('client_uuid must be a valid UUID').transform((v) => v.toLowerCase()),
  category: z.enum(CATEGORIES),
  description: z.string().trim().min(10, 'Description must be at least 10 characters').max(2000),
  lat: z.number().min(-90).max(90),
  lng: z.number().min(-180).max(180),
});

const reportIdParams = z.object({
  id: z.uuid('Report id must be a valid UUID'),
});

const paginationQuery = z.object({
  limit: z.coerce.number().int().min(1).max(100).default(50),
  offset: z.coerce.number().int().min(0).default(0),
});

const nearFilterSchema = z
  .string()
  .trim()
  .transform((raw, ctx) => {
    const parts = raw.split(',').map((p) => Number(p.trim()));
    if (parts.length !== 3 || parts.some((n) => !Number.isFinite(n))) {
      ctx.addIssue({
        code: z.ZodIssueCode.custom,
        message: 'near must be formatted as lat,lng,radius_km',
      });
      return z.NEVER;
    }
    const [lat, lng, radiusKm] = parts;
    if (lat < -90 || lat > 90 || lng < -180 || lng > 180 || radiusKm <= 0 || radiusKm > 200) {
      ctx.addIssue({
        code: z.ZodIssueCode.custom,
        message: 'near coordinates out of range or radius_km not in (0, 200]',
      });
      return z.NEVER;
    }
    return { lat, lng, radiusKm };
  });

const listResponderFeedQuery = z
  .object({
    category: z.enum(CATEGORIES).optional(),
    status: z.enum(REPORT_STATUSES).optional(),
    priority_min: z.coerce.number().int().min(0).max(100).optional(),
    priority_max: z.coerce.number().int().min(0).max(100).optional(),
    near: nearFilterSchema.optional(),
    page: z.coerce.number().int().min(1).default(1),
    limit: z.coerce.number().int().min(1).max(100).default(20),
  })
  .refine(
    (q) => q.priority_min === undefined || q.priority_max === undefined || q.priority_min <= q.priority_max,
    { message: 'priority_min cannot be greater than priority_max' },
  );

const updateStatusBody = z.object({
  status: z.enum(REPORT_STATUSES),
  note: z.string().trim().max(500).nullable().optional(),
  volunteer_id: z.uuid('volunteer_id must be a valid UUID').optional(),
});

module.exports = {
  CATEGORIES,
  REPORT_STATUSES,
  createReportBody,
  reportIdParams,
  paginationQuery,
  listResponderFeedQuery,
  updateStatusBody,
};
