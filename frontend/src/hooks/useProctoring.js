import { useCallback, useEffect, useRef, useState } from "react";

const MAX_WARNINGS = 2;

export function useProctoring({ enabled, onTerminate }) {
  const [warnings, setWarnings] = useState(0);
  const [violations, setViolations] = useState([]);
  const [lastWarning, setLastWarning] = useState(null);
  const terminatingRef = useRef(false);
  const violationsRef = useRef([]);

  const recordViolation = useCallback(
    (type, message) => {
      if (!enabled || terminatingRef.current) return;

      const entry = `${new Date().toLocaleTimeString()} — ${type}: ${message}`;
      violationsRef.current = [...violationsRef.current, entry];
      setViolations(violationsRef.current);
      setLastWarning(message);

      setWarnings((prev) => {
        const next = prev + 1;
        if (next >= MAX_WARNINGS) {
          terminatingRef.current = true;
          onTerminate?.(type, message, violationsRef.current);
        }
        return next;
      });
    },
    [enabled, onTerminate]
  );

  useEffect(() => {
    if (!enabled) return;

    const onVisibility = () => {
      if (document.hidden) {
        recordViolation(
          "TAB_SWITCH",
          "You left the interview tab. Stay on this tab during the interview."
        );
      }
    };

    const onBlur = () => {
      recordViolation(
        "WINDOW_BLUR",
        "Interview window lost focus. Do not switch apps or windows."
      );
    };

    const onFullscreenChange = () => {
      if (!document.fullscreenElement) {
        recordViolation(
          "FULLSCREEN_EXIT",
          "You exited fullscreen mode. Interviews must stay in fullscreen."
        );
      }
    };

    const onBeforeUnload = (e) => {
      e.preventDefault();
      e.returnValue = "";
    };

    const onCopy = (e) => e.preventDefault();
    const onPaste = (e) => e.preventDefault();
    const onContextMenu = (e) => e.preventDefault();

    document.addEventListener("visibilitychange", onVisibility);
    window.addEventListener("blur", onBlur);
    document.addEventListener("fullscreenchange", onFullscreenChange);
    window.addEventListener("beforeunload", onBeforeUnload);
    document.addEventListener("copy", onCopy);
    document.addEventListener("paste", onPaste);
    document.addEventListener("contextmenu", onContextMenu);

    return () => {
      document.removeEventListener("visibilitychange", onVisibility);
      window.removeEventListener("blur", onBlur);
      document.removeEventListener("fullscreenchange", onFullscreenChange);
      window.removeEventListener("beforeunload", onBeforeUnload);
      document.removeEventListener("copy", onCopy);
      document.removeEventListener("paste", onPaste);
      document.removeEventListener("contextmenu", onContextMenu);
    };
  }, [enabled, recordViolation]);

  const resetProctoring = useCallback(() => {
    violationsRef.current = [];
    setWarnings(0);
    setViolations([]);
    setLastWarning(null);
    terminatingRef.current = false;
  }, []);

  return {
    warnings,
    maxWarnings: MAX_WARNINGS,
    violations,
    lastWarning,
    resetProctoring,
    recordViolation,
  };
}

export async function requestFullscreen(element) {
  const el = element || document.documentElement;
  if (el.requestFullscreen) {
    await el.requestFullscreen();
  } else if (el.webkitRequestFullscreen) {
    await el.webkitRequestFullscreen();
  }
}

export async function exitFullscreen() {
  if (document.fullscreenElement) {
    await document.exitFullscreen();
  }
}
