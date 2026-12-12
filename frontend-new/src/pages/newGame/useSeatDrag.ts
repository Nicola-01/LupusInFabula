import { useEffect, useRef, useState, type PointerEvent as ReactPointerEvent, type RefObject } from "react";
import { seatIndexAt } from "./helpers";

export type Drag = { name: string; x: number; y: number; target: number };

const DRAG_START_PX = 8;

/**
 * Drag a seated player to another seat. Press and move past 8px starts the drag; the drop seat is the
 * one nearest to the pointer. Window listeners, because React moves the token while dragging.
 */
export function useSeatDrag(
  tableRef: RefObject<HTMLDivElement | null>,
  count: number,
  onDrop: (name: string, to: number) => void,
) {
  const [drag, setDrag] = useState<Drag | null>(null);
  // a drag ends with a click event on the same token: that click must not select
  const dragged = useRef(false);
  // removes the window listeners of the drag in progress (if any)
  const stopListening = useRef<(() => void) | null>(null);
  useEffect(() => () => stopListening.current?.(), []);

  const seatAt = (x: number, y: number) => {
    const r = tableRef.current?.getBoundingClientRect();
    if (!r) return 0;
    return seatIndexAt(x - (r.left + r.width / 2), y - (r.top + r.height / 2), count);
  };

  const onPress = (e: ReactPointerEvent, name: string) => {
    if (e.pointerType === "mouse" && e.button !== 0) return;
    stopListening.current?.();
    dragged.current = false;
    const start = { x: e.clientX, y: e.clientY };
    let active = false;

    const move = (ev: PointerEvent) => {
      if (!active) {
        if (Math.hypot(ev.clientX - start.x, ev.clientY - start.y) < DRAG_START_PX) return;
        active = true;
      }
      setDrag({ name, x: ev.clientX, y: ev.clientY, target: seatAt(ev.clientX, ev.clientY) });
    };

    const end = (ev: PointerEvent, cancelled: boolean) => {
      stop();
      if (!active) return; // a plain tap: the click does the selection
      // the trailing click (if any) comes in this same task; often there is none (touch, or released on
      // another element), and a flag left set would swallow the next real tap
      dragged.current = true;
      setTimeout(() => (dragged.current = false));
      setDrag(null);
      if (!cancelled) onDrop(name, seatAt(ev.clientX, ev.clientY));
    };
    const up = (ev: PointerEvent) => end(ev, false);
    const cancel = (ev: PointerEvent) => end(ev, true);
    const stop = () => {
      window.removeEventListener("pointermove", move);
      window.removeEventListener("pointerup", up);
      window.removeEventListener("pointercancel", cancel);
      stopListening.current = null;
    };

    window.addEventListener("pointermove", move);
    window.addEventListener("pointerup", up);
    window.addEventListener("pointercancel", cancel);
    stopListening.current = stop;
  };

  /** True once after a drag, so the click that follows it is ignored. */
  const consumeDragClick = () => {
    const was = dragged.current;
    dragged.current = false;
    return was;
  };

  return { drag, onPress, consumeDragClick };
}
