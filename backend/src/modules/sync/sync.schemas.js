const { z } = require('zod');
const { CATEGORIES } = require('../reports/reports.schemas');

const syncReportsBody = z.object({
  reports: z.array(z.unknown()).min(1, 'At least one report is required').max(100, 'Maximum 100 reports per batch'),
});

const syncReportItemSchema = z.object({
  client_uuid: z.uuid('client_uuid must be a valid UUID'),
  category: z.enum(CATEGORIES),
  description: z.string().trim().min(10, 'description must be at least 10 characters').max(2000),
  latitude: z.number().min(-90).max(90),
  longitude: z.number().min(-180).max(180),
  created_at_client: z.string().datetime({ offset: true }).optional(),
});

module.exports = {
  syncReportsBody,
  syncReportItemSchema,
};
