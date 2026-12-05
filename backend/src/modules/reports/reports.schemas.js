const { z } = require('zod');

const CATEGORIES = ['flood', 'fire', 'medical', 'road_blockage', 'missing_person', 'other'];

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

module.exports = { CATEGORIES, createReportBody, reportIdParams, paginationQuery };
