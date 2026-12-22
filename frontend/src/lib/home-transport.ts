import { z } from "zod";
import type { ServerMessage } from "@/generated/api-types";
import type { HomeDataPatch, SystemStatus } from "./home-types";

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
    fan: z.object({ on: z.boolean(), synchronized: z.boolean() }).strict().optional(),
    heaterState: z.enum(["hot", "cold"]).optional(),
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

const itemPatch = <T extends z.ZodObject<{ id: z.ZodString }>>(schema: T) =>
  schema.partial().extend({ id: idSchema });

const homeDataPatchSchema = z
  .object({
    energy: z
      .object({
        solar: powerReadingSchema.extend({ discarded: powerSchema }).partial().optional(),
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

const systemStatusSchema: z.ZodType<SystemStatus> = z
  .object({
    energy: z
      .object({
        solarWatts: z.number().finite(),
        solarDiscardedWatts: z.number().finite(),
        gridWatts: z.number().finite(),
        homeConsumptionWatts: z.number().finite(),
        batteryWatts: z.number().finite(),
        batterySoc: z.number().finite(),
      })
      .strict(),
    temperatures: z
      .object({
        batteryCelsius: z.number().finite(),
        outdoorCelsius: z.number().finite(),
        batteriesClosetCelsius: z.number().finite(),
        electronicsClosetCelsius: z.number().finite(),
        waterHeaterCelsius: z.number().finite(),
        batteryFanOn: z.boolean(),
        batteryFanSynchronized: z.boolean(),
        electronicsFanOn: z.boolean(),
        electronicsFanSynchronized: z.boolean(),
        temperatureControllerOffline: z.boolean(),
        heaterHot: z.boolean(),
        heaterControllerOffline: z.boolean(),
      })
      .strict(),
  })
  .strict();
const serverMessageSchema: z.ZodType<ServerMessage> = z.discriminatedUnion("type", [
  z.object({ type: z.literal("snapshot"), data: systemStatusSchema }).strict(),
  z.object({ type: z.literal("update"), data: systemStatusSchema }).strict(),
]);

export function transformServerMessage(raw: unknown): ServerMessage {
  return serverMessageSchema.parse(raw);
}

export function transformMockPatch(raw: unknown): HomeDataPatch {
  return homeDataPatchSchema.parse(raw);
}
