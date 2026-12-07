const { z } = require('zod');

const FACILITY_TYPES = ['shelter', 'hospital', 'relief_center'];

const facilityIdParams = z.object({
  id: z.uuid('Facility id must be a valid UUID'),
});

const listFacilitiesQuery = z.object({
  type: z.enum(FACILITY_TYPES).optional(),
  active_only: z
    .enum(['true', 'false'])
    .transform((v) => v === 'true')
    .default('true'),
  limit: z.coerce.number().int().min(1).max(100).default(50),
  offset: z.coerce.number().int().min(0).default(0),
});

const nearbyFacilitiesQuery = z.object({
  lat: z.coerce.number().min(-90).max(90),
  lng: z.coerce.number().min(-180).max(180),
  radius_km: z.coerce.number().positive().max(200).default(10),
  type: z.enum(FACILITY_TYPES).optional(),
  limit: z.coerce.number().int().min(1).max(100).default(50),
});

const createFacilityBody = z.object({
  name: z.string().trim().min(2).max(150),
  type: z.enum(FACILITY_TYPES),
  lat: z.number().min(-90).max(90),
  lng: z.number().min(-180).max(180),
  address: z.string().trim().max(500).nullable().optional(),
  capacity: z.number().int().min(0).max(1000000).nullable().optional(),
  phone: z.string().trim().max(30).nullable().optional(),
  is_active: z.boolean().default(true),
});

const updateFacilityBody = z
  .object({
    name: z.string().trim().min(2).max(150).optional(),
    type: z.enum(FACILITY_TYPES).optional(),
    lat: z.number().min(-90).max(90).optional(),
    lng: z.number().min(-180).max(180).optional(),
    address: z.string().trim().max(500).nullable().optional(),
    capacity: z.number().int().min(0).max(1000000).nullable().optional(),
    phone: z.string().trim().max(30).nullable().optional(),
    is_active: z.boolean().optional(),
  })
  .refine(
    (b) => Object.keys(b).length > 0 && ((b.lat === undefined) === (b.lng === undefined)),
    { message: 'Provide at least one field to update, and send lat and lng together' },
  );

module.exports = {
  FACILITY_TYPES,
  facilityIdParams,
  listFacilitiesQuery,
  nearbyFacilitiesQuery,
  createFacilityBody,
  updateFacilityBody,
};
