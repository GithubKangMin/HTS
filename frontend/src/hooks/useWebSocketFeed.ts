import { useEffect, useRef } from 'react';

function buildWsUrl(path: string) {
  const envBase = import.meta.env.VITE_WS_BASE as string | undefined;
  if (envBase) {
    return `${envBase}${path}`;
  }

  const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
  const host = window.location.hostname;
  return `${protocol}//${host}:8080${path}`;
}

export function useWebSocketFeed(path: string, onMessage: (payload: unknown) => void) {
  const onMessageRef = useRef(onMessage);

  useEffect(() => {
    onMessageRef.current = onMessage;
  }, [onMessage]);

  useEffect(() => {
    const ws = new WebSocket(buildWsUrl(path));
    ws.onmessage = (event) => {
      try {
        const payload = JSON.parse(event.data);
        onMessageRef.current(payload);
      } catch {
        // ignore malformed message
      }
    };

    return () => {
      ws.close();
    };
  }, [path]);
}
