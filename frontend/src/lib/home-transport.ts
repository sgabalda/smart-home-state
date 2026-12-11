import { z } from "zod";
import type { HomeData, HomeDataPatch } from "./home-types";

const idSchema = z.string().min(1).max(64);
const statusSchema = z.enum(["syncing", "warning", "error"]);
const powerSchema = z.number().finite().min(-1_000_000).max(1_000_000);
const energySchema = z.number().finite().min(0).max(1_000_000);

const liveReadingSchema = z
  .object({ power: powerSchema, status: statusSchema.optional() })
  .strict();
const powerReadingSchema = liveReadingSchema.extend({ today: energySchema });
const temperatureSchema = z
  .object({
    id: idSchema,
    label: z.string().min(1).max(100),
    value: z.number().finite().min(-100).max(150),
    status: statusSchema.optional(),
  })
  .strict();
const reservoirSchema = z
  .object({
    id: idSchema,
    label: z.string().min(1).max(100),
    capacity: z.number().finite().positive().max(1_000_000_000),
    height: z.number().finite().min(0).max(100),
    pct: z.number().finite().min(0).max(100),
    status: statusSchema.optional(),
  })
  .strict();
const pumpSchema = z
  .object({ id: idSchema, label: z.string().min(1).max(100), on: z.boolean() })
  .strict();
const loadSchema = z
  .object({
    id: idSchema,
    label: z.string().min(1).max(100),
    state: z.enum(["on", "off", "disabled"]),
    power: powerSchema,
    today: energySchema,
    status: statusSchema.optional(),
  })
  .strict();

const homeSnapshotSchema = z
  .object({
    energy: z
      .object({
        solarEast: powerReadingSchema,
        solarWest: powerReadingSchema,
        grid: liveReadingSchema.extend({
          imported: energySchema,
          exported: energySchema,
        }),
        battery: liveReadingSchema.extend({
          soc: z.number().finite().min(0).max(100),
          temp: z.number().finite().min(-100).max(150),
          charged: energySchema,
          discharged: energySchema,
        }),
        home: powerReadingSchema,
      })
      .strict(),
    temps: z.array(temperatureSchema).max(100),
    water: z
      .object({
        reservoirs: z.array(reservoirSchema).max(100),
        pumps: z.array(pumpSchema).max(100),
      })
      .strict(),
    loads: z.array(loadSchema).max(100),
  })
  .strict();

const itemPatch = <T extends z.ZodObject<{ id: z.ZodString }>>(schema: T) =>
  schema.partial().extend({ id: idSchema });

const homePatchSchema = z
  .object({
    energy: z
      .object({
        solarEast: powerReadingSchema.partial().optional(),
        solarWest: powerReadingSchema.partial().optional(),
        grid: liveReadingSchema
          .extend({ imported: energySchema, exported: energySchema })
          .partial()
          .optional(),
        battery: liveReadingSchema
          .extend({
            soc: z.number().finite().min(0).max(100),
            temp: z.number().finite().min(-100).max(150),
            charged: energySchema,
            discharged: energySchema,
          })
          .partial()
          .optional(),
        home: powerReadingSchema.partial().optional(),
      })
      .strict()
      .optional(),
    temps: z.array(itemPatch(temperatureSchema)).max(100).optional(),
    water: z
      .object({
        reservoirs: z.array(itemPatch(reservoirSchema)).max(100).optional(),
        pumps: z.array(itemPatch(pumpSchema)).max(100).optional(),
      })
      .strict()
      .optional(),
    loads: z.array(itemPatch(loadSchema)).max(100).optional(),
  })
  .strict();

/** HTTP integration seam: adapt the backend's snapshot JSON here when its contract is known. */
export function transformHttpData(raw: unknown): HomeData {
  return homeSnapshotSchema.parse(raw) as HomeData;
}

/** WebSocket integration seam: adapt the backend's message JSON to a canonical patch here. */
export function transformWsMessage(raw: unknown): HomeDataPatch {
  return homePatchSchema.parse(raw) as HomeDataPatch;
}
