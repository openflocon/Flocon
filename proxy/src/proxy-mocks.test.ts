import { expect, test } from "bun:test";
import { createServer, request } from "node:http";
import * as mockttp from "mockttp";
import { installProxyMocks, parseProxyMocks } from "./proxy-mocks";

test("proxy mocks override the upstream per device and can be replaced live", async () => {
  let upstreamHits = 0;
  const upstream = createServer((_req, res) => {
    upstreamHits++;
    res.end("upstream");
  });
  await new Promise<void>((resolve) => upstream.listen(0, "127.0.0.1", resolve));
  const upstreamAddress = upstream.address();
  if (!upstreamAddress || typeof upstreamAddress === "string") throw new Error("Missing test upstream");

  const url = `http://127.0.0.1:${upstreamAddress.port}/users?page=1`;
  const proxy = mockttp.getLocal();
  let deviceId = "phone";
  let mocks = parseProxyMocks([
    {
      deviceId: "phone",
      mock: {
        expectation: { method: "GET", urlPattern: `\\Q${url}\\E` },
        response: { httpCode: 418, body: "mocked", mediaType: "text/plain", headers: { "X-Mocked": "true" }, delay: 50 },
      },
    },
  ]);

  try {
    await installProxyMocks(proxy, () => mocks, () => deviceId);
    await proxy.start(0);
    const send = (method: string, path = url) => new Promise<{ status?: number; mocked?: string; body: string }>((resolve, reject) => {
      const req = request({ host: "127.0.0.1", port: proxy.port, path, method }, (res) => {
        let body = "";
        res.setEncoding("utf8").on("data", (chunk) => { body += chunk; });
        res.on("end", () => resolve({ status: res.statusCode, mocked: res.headers["x-mocked"] as string, body }));
        res.on("error", reject);
      });
      req.on("error", reject);
      req.end();
    });

    const started = Date.now();
    expect(await send("GET")).toEqual({ status: 418, mocked: "true", body: "mocked" });
    expect(Date.now() - started).toBeGreaterThanOrEqual(50);
    expect(upstreamHits).toBe(0);
    expect((await send("GET", url + "0")).body).toBe("upstream");
    expect((await send("POST")).body).toBe("upstream");

    deviceId = "other";
    expect((await send("GET")).body).toBe("upstream");

    mocks = parseProxyMocks([
      {
        deviceId: null,
        mock: {
          expectation: { method: "*", urlPattern: ".*" },
          response: { errorException: "java.io.IOException" },
        },
      },
    ]);
    await expect(send("GET")).rejects.toThrow();
    expect(upstreamHits).toBe(3);

    mocks = parseProxyMocks([]);
    expect((await send("GET")).body).toBe("upstream");
  } finally {
    await proxy.stop();
    await new Promise<void>((resolve) => upstream.close(() => resolve()));
  }
});
