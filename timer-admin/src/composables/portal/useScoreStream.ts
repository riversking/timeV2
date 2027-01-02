import { onBeforeUnmount } from "vue";
import { openScoreStream } from "@/api/portal";

export interface ScoreUpdatePayload {
  gameId: number;
  awayTeamScore?: number;
  homeTeamScore?: number;
  isClosed?: boolean;
  status?: string;
  period?: number;
  clock?: string;
  statusDetail?: string;
}

export interface GameDetailUpdatePayload {
  gameId: number;
}

export interface ScoreStreamHandlers {
  onScoreUpdate?: (data: ScoreUpdatePayload) => void;
  onGameDetailUpdate?: (data: GameDetailUpdatePayload) => void;
}

/**
 * 比分实时推送：统一 SSE 连接 + 断线重连（10s）+ 组件卸载清理。
 * 服务重启等场景下 EventSource 收到非 200 响应会永久关闭，必须手动重连。
 */
export function useScoreStream(handlers: ScoreStreamHandlers) {
  let source: EventSource | null = null;
  let retryTimer: number | null = null;
  let disposed = false;

  const parse = <T>(event: MessageEvent): T | null => {
    try {
      return JSON.parse(event.data) as T;
    } catch (error) {
      console.error("解析比分推送失败:", error);
      return null;
    }
  };

  const connect = () => {
    if (disposed) return;
    source = openScoreStream();
    source.addEventListener("scoreUpdate", ((event: MessageEvent) => {
      const data = parse<ScoreUpdatePayload>(event);
      if (data) handlers.onScoreUpdate?.(data);
    }) as EventListener);
    if (handlers.onGameDetailUpdate) {
      source.addEventListener("gameDetailUpdate", ((event: MessageEvent) => {
        const data = parse<GameDetailUpdatePayload>(event);
        if (data) handlers.onGameDetailUpdate?.(data);
      }) as EventListener);
    }
    source.onerror = () => {
      source?.close();
      source = null;
      if (retryTimer) {
        window.clearTimeout(retryTimer);
      }
      if (!disposed) {
        retryTimer = window.setTimeout(connect, 10_000);
      }
    };
  };

  const disconnect = () => {
    disposed = true;
    if (retryTimer) {
      window.clearTimeout(retryTimer);
      retryTimer = null;
    }
    source?.close();
    source = null;
  };

  connect();
  onBeforeUnmount(disconnect);
  return { disconnect };
}