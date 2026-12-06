import { validateHeaderName, validateHeaderValue } from "node:http";
import * as mockttp from "mockttp";

export const MOCK_RULE_ID = "flocon-network-mock";

type MockRule = {
  deviceId: string | null;
  method: string;
  url: RegExp;
  response: mockttp.requestHandlerDefinitions.CallbackResponseResult;
  delay: number;
};

function urlRegex(pattern: string): RegExp {
  // Kotlin's Regex.escape (used by "Create mock from call") wraps literals in \Q…\E.
  const source = pattern.replace(/\\Q([\s\S]*?)(?:\\E|$)|\\[\s\S]/g, (token, literal) =>
    literal === undefined ? token : literal.replace(/[.*+?^${}()|[\]\\]/g, "\\$&"),
  );
  const prefix = /^\(\?([ims]+)\)/.exec(source);
  const flags = prefix?.[1] ?? "";
  return new RegExp(`(?:${source.slice(prefix?.[0].length ?? 0)})(?![\\s\\S])`, `${flags}y`);
}

export function parseProxyMocks(value: unknown[]): MockRule[] {
  return value.flatMap<MockRule>((entry) => {
    const { deviceId, mock } = (entry ?? {}) as {
      deviceId?: unknown;
      mock?: {
        expectation?: { urlPattern?: string; method?: string };
        response?: { httpCode?: number; body?: string; mediaType?: string; headers?: Record<string, string>; delay?: number; errorException?: string };
      };
    };
    const { expectation, response } = mock ?? {};
    if ((deviceId !== null && typeof deviceId !== "string") ||
        typeof expectation?.urlPattern !== "string" || typeof expectation.method !== "string" || !response) return [];

    let url: RegExp;
    try {
      url = urlRegex(expectation.urlPattern);
    } catch (error) {
      console.warn("Ignoring invalid proxy mock URL pattern:", error);
      return [];
    }

    const { httpCode, body, mediaType, headers, errorException, delay } = response;
    const mockDelay = typeof delay === "number" && delay > 0 ? Math.min(delay, 2_147_483_647) : 0;
    const criteria = { deviceId, method: expectation.method.toUpperCase(), url, delay: mockDelay };
    if (typeof errorException === "string") return [{ ...criteria, response: "close" }];
    if (typeof httpCode !== "number" || !Number.isInteger(httpCode) || httpCode < 100 || httpCode > 599) return [];

    const responseHeaders: Record<string, string> = Object.create(null);
    const configuredHeaders = { "content-type": mediaType, ...headers };
    for (const [name, value] of Object.entries(configuredHeaders)) {
      const key = name.toLowerCase();
      // The captured response may have been framed or compressed for a different body.
      if (["content-length", "transfer-encoding", "connection", "content-encoding", "keep-alive", "trailer", "upgrade"].includes(key)) continue;
      if (typeof value !== "string") continue;
      try {
        validateHeaderName(key);
        validateHeaderValue(key, value);
        responseHeaders[key] = value;
      } catch {
        console.warn("Ignoring invalid proxy mock response header:", key);
      }
    }

    return [{ ...criteria, response: { statusCode: httpCode, body: body ?? "", headers: responseHeaders } }];
  });
}

// The standard callback matcher waits for the entire upload even if no mock matches.
// Match the URL and method directly so passthrough can still stream the request.
class ProxyMockMatcher extends mockttp.matchers.CallbackMatcher {
  constructor(private readonly select: (request: mockttp.OngoingRequest) => boolean) {
    super(() => false);
  }

  override async matches(request: mockttp.OngoingRequest): Promise<boolean> {
    return this.select(request);
  }
}

export async function installProxyMocks(
  proxy: mockttp.Mockttp,
  rules: () => MockRule[],
  deviceIdOf: (remoteIp: string | undefined) => string,
): Promise<void> {
  const selectedMocks = new Map<string, MockRule>();
  await proxy.addRequestRules({
    id: MOCK_RULE_ID,
    matchers: [new ProxyMockMatcher((request) => {
      const deviceId = deviceIdOf(request.remoteIpAddress);
      const mock = rules().find((rule) => {
        if (rule.deviceId !== null && rule.deviceId !== deviceId) return false;
        if (rule.method !== "*" && rule.method !== request.method.toUpperCase()) return false;
        rule.url.lastIndex = 0;
        return rule.url.test(request.url);
      });
      if (!mock) return false;
      selectedMocks.set(request.id, mock);
      return true;
    })],
    completionChecker: new mockttp.completionCheckers.Always(),
    handler: new mockttp.requestHandlerDefinitions.CallbackHandlerDefinition(async (request) => {
      const mock = selectedMocks.get(request.id);
      selectedMocks.delete(request.id);
      if (!mock) return "close";
      if (mock.delay) await new Promise((resolve) => setTimeout(resolve, mock.delay));
      return typeof mock.response === "string" ? mock.response : { ...mock.response };
    }),
  });
  await proxy.forUnmatchedRequest().thenPassThrough();
  await proxy.on("abort", (request) => { selectedMocks.delete(request.id); });
}
