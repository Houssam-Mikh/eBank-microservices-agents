import Fastify from "fastify";
import type { Pool } from "pg";
import { invalidRequest, type CustomerApiError } from "./customers/customer.contract.js";
import { createCustomerRepository } from "./customers/customer.repository.js";
import { registerCustomerRoutes } from "./customers/customer.routes.js";
import { createCustomerService } from "./customers/customer.service.js";

export function createApp(database: Pool, logger = false) {
  const app = Fastify({
    logger,
    ajv: { customOptions: { coerceTypes: false, removeAdditional: false } },
  });

  app.setErrorHandler((error, request, reply) => {
    if (error instanceof Error && "statusCode" in error &&
        typeof error.statusCode === "number" && error.statusCode >= 400 && error.statusCode < 500) {
      return reply.code(error.statusCode).send(invalidRequest);
    }

    request.log.error({ err: error }, "Customer request failed");
    const body: CustomerApiError = {
      code: "INTERNAL_ERROR",
      errorMessage: "The request could not be completed.",
    };
    return reply.code(500).send(body);
  });

  const repository = createCustomerRepository(database);
  const service = createCustomerService(repository);
  registerCustomerRoutes(app, service);

  return app;
}
