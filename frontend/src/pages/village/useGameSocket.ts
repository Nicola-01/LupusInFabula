import { useCallback, useEffect, useRef, useState } from "react";
import type { PackDraft } from "./play/packState";

type Votes = Record<string, string | null>;

/**
 * Live channel of one game (`/gameWS/{publicId}`).
 * Server messages: `{type:"update"}` (reload the game), `{type:"votes", votes}` (master's draft) and
 * `{type:"pack", round, sender, draft}` (a pack mate's draft `{attack, actor, targets}`, the other living pack members only).
 * Client messages: `sendVotes` and `sendPack` (my draft; an empty draft means no choice now).
 */
export function useGameSocket(
  publicId: string,
  handlers: { onUpdate: () => void; onVotes: (votes: Votes) => void; onPack: (round: number, sender: string, draft: PackDraft) => void },
): { sendVotes: (votes: Votes) => void; sendPack: (draft: PackDraft) => void; connected: boolean } {
  // the effect below must not restart the socket when the callbacks change identity
  const handlersRef = useRef(handlers);
  useEffect(() => {
    handlersRef.current = handlers;
  });

  const wsRef = useRef<WebSocket | null>(null);
  const [connected, setConnected] = useState(false);

  useEffect(() => {
    let closed = false;
    let opened = false;
    let timer: ReturnType<typeof setTimeout> | undefined;
    let ws: WebSocket | undefined;
    let attempts = 0; // failed connections in a row: the retry delay doubles up to 30s

    const connect = () => {
      const proto = location.protocol === "https:" ? "wss" : "ws";
      ws = new WebSocket(`${proto}://${location.host}/gameWS/${publicId}`);
      wsRef.current = ws;

      ws.onopen = () => {
        setConnected(true);
        attempts = 0;
        // a re-connection may have missed updates: reload
        if (opened) handlersRef.current.onUpdate();
        opened = true;
      };

      ws.onmessage = (e) => {
        let msg: { type?: unknown; votes?: unknown; round?: unknown; sender?: unknown; draft?: unknown };
        try {
          msg = JSON.parse(e.data);
        } catch {
          return; // malformed: ignore
        }
        if (msg?.type === "update") handlersRef.current.onUpdate();
        else if (msg?.type === "votes" && typeof msg.votes === "object" && msg.votes !== null)
          handlersRef.current.onVotes(msg.votes as Votes);
        else if (
          msg?.type === "pack" &&
          typeof msg.round === "number" &&
          typeof msg.sender === "string" &&
          typeof msg.draft === "object" &&
          msg.draft !== null
        )
          handlersRef.current.onPack(msg.round, msg.sender, msg.draft as PackDraft);
      };

      ws.onclose = (e) => {
        setConnected(false);
        // 1003: the game does not exist, retrying is pointless
        if (closed || e.code === 1003) return;
        timer = setTimeout(connect, Math.min(2000 * 2 ** attempts, 30000));
        attempts += 1;
      };
    };

    connect();
    return () => {
      closed = true;
      clearTimeout(timer);
      ws?.close();
      wsRef.current = null;
    };
  }, [publicId]);

  const sendVotes = useCallback((votes: Votes) => {
    const ws = wsRef.current;
    if (ws?.readyState === WebSocket.OPEN) ws.send(JSON.stringify({ type: "votes", votes }));
  }, []);

  const sendPack = useCallback((draft: PackDraft) => {
    const ws = wsRef.current;
    if (ws?.readyState === WebSocket.OPEN) ws.send(JSON.stringify({ type: "pack", draft }));
  }, []);

  return { sendVotes, sendPack, connected };
}
