type ConfigEnvironment = {
  propertySources: Array<{ source: Record<string, unknown> }>;
};

export async function loadConfig() {
  const configServerUrl = process.env.CONFIG_SERVER_URL ?? "http://127.0.0.1:8888";
  const endpoint = new URL("/customer-service/default", configServerUrl);
  const response = await fetch(endpoint, { signal: AbortSignal.timeout(5_000) }).catch((cause: unknown) => {
    throw new Error(`Could not reach Config Server at ${endpoint.origin}.`, { cause });
  });
  if (!response.ok) {
    throw new Error(`Config Server returned HTTP ${response.status} for customer-service.`);
  }

  const environment: ConfigEnvironment = await response.json();
  const settings: Record<string, unknown> = Object.assign(
    {}, ...environment.propertySources.reverse().map(({ source }) => source),
  );
  const host = process.env.HOST ?? settings["server.address"];
  const port = Number(process.env.PORT ?? settings["server.port"]);
  const accountServiceUrl = process.env.ACCOUNT_SERVICE_URL ?? settings["account-service.url"];

  if (typeof host !== "string" || !host.trim()) {
    throw new Error("Customer configuration requires server.address.");
  }
  if (!Number.isInteger(port) || port < 1 || port > 65_535) {
    throw new Error("Customer configuration requires a server.port between 1 and 65535.");
  }
  if (typeof accountServiceUrl !== "string" || !/^https?:$/.test(new URL(accountServiceUrl).protocol)) {
    throw new Error("Customer configuration requires an HTTP(S) account-service.url.");
  }

  return { host, port, accountServiceUrl };
}
