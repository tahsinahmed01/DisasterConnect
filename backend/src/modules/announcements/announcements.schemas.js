const { z } = require('zod');

const SEVERITIES = ['info', 'warning', 'critical'];

const announcementIdParams = z.object({
  id: z.uuid('Announcement id must be a valid UUID'),
});

const paginationQuery = z.object({
  limit: z.coerce.number().int().min(1).max(100).default(50),
  offset: z.coerce.number().int().min(0).default(0),
});

const createAnnouncementBody = z.object({
  title: z.string().trim().min(3).max(200),
  body: z.string().trim().min(5).max(5000),
  severity: z.enum(SEVERITIES).default('info'),
  is_published: z.boolean().default(false),
});

const updateAnnouncementBody = z
  .object({
    title: z.string().trim().min(3).max(200).optional(),
    body: z.string().trim().min(5).max(5000).optional(),
    severity: z.enum(SEVERITIES).optional(),
  })
  .refine((b) => Object.keys(b).length > 0, {
    message: 'Provide at least one of: title, body, severity',
  });

const publishAnnouncementBody = z.object({
  is_published: z.boolean(),
});

module.exports = {
  SEVERITIES,
  announcementIdParams,
  paginationQuery,
  createAnnouncementBody,
  updateAnnouncementBody,
  publishAnnouncementBody,
};
