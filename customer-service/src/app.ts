import { fileURLToPath } from "node:url";
import express, { type ErrorRequestHandler } from "express";
import type { Pool } from "pg";
import swaggerUi from "swagger-ui-express";
import { AccountServiceError, createAccountClient } from "./customers/account.client.js";
import { invalidRequest, type CustomerApiError } from "./customers/customer.contract.js";
import { createCustomerRepository } from "./customers/customer.repository.js";
import { registerCustomerRoutes } from "./customers/customer.routes.js";
import { createCustomerService } from "./customers/customer.service.js";

const openApiPath = fileURLToPath(new URL("../openapi.yaml", import.meta.url));

export function createApp(
  database: Pool,
  logger = false,
  accounts = createAccountClient(process.env.ACCOUNT_SERVICE_URL ?? "http://127.0.0.1:8082"),
) {
  const app = express();
  app.disable("x-powered-by");
  app.enable("case sensitive routing");
  app.enable("strict routing");

  if (logger) {
    app.use((request, response, next) => {
      response.once("finish", () => {
        console.info(request.method, request.path, response.statusCode);
      });
      next();
    });
  }

  const repository = createCustomerRepository(database);
  const service = createCustomerService(repository, accounts);
  registerCustomerRoutes(app, service);

  app.get("/openapi.yaml", (_request, response) => {
    response.type("application/yaml").sendFile(openApiPath);
  });
  app.get("/swaggeer", (_request, response) => {
    response.redirect("/api-docs/");
  });
  app.use("/api-docs", swaggerUi.serve, swaggerUi.setup(undefined, {
    swaggerOptions: { url: "/openapi.yaml", validatorUrl: null },
  }));

  app.use((request, response) => {
    response.status(404).json({
      message: `Route ${request.method}:${request.originalUrl} not found`,
      error: "Not Found",
      statusCode: 404,
    });
  });

  const handleError: ErrorRequestHandler = (error: unknown, _request, response, next) => {
    if (response.headersSent) {
      next(error);
      return;
    }
    if (error instanceof AccountServiceError) {
      const body: CustomerApiError = error.status === 409
        ? { code: "ACCOUNT_PROVISIONING_CONFLICT", errorMessage: "The initial account could not be reserved." }
        : { code: "ACCOUNT_SERVICE_UNAVAILABLE", errorMessage: "Account service is unavailable. Please retry." };
      response.status(error.status).json(body);
      return;
    }
    if (error instanceof Error && "statusCode" in error &&
        typeof error.statusCode === "number" && error.statusCode >= 400 && error.statusCode < 500) {
      response.status(error.statusCode).json(invalidRequest);
      return;
    }

    if (logger) {
      console.error("Customer request failed", error);
    }
    const body: CustomerApiError = {
      code: "INTERNAL_ERROR",
      errorMessage: "The request could not be completed.",
    };
    response.status(500).json(body);
  };
  app.use(handleError);

  return app;
}
