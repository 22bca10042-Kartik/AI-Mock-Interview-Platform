import { useCallback, useEffect, useRef, useState } from "react";

export function useCamera() {
  const videoRef = useRef(null);
  const streamRef = useRef(null);
  const [stream, setStream] = useState(null);
  const [active, setActive] = useState(false);
  const [error, setError] = useState(null);

  const attachStream = useCallback(() => {
    const video = videoRef.current;
    const mediaStream = streamRef.current;
    if (!video || !mediaStream) return false;

    if (video.srcObject !== mediaStream) {
      video.srcObject = mediaStream;
    }
    video.muted = true;
    video.playsInline = true;
    video.autoplay = true;

    const playPromise = video.play();
    if (playPromise !== undefined) {
      playPromise
        .then(() => setActive(true))
        .catch(() => {
          setTimeout(() => video.play().then(() => setActive(true)).catch(() => {}), 300);
        });
    } else {
      setActive(true);
    }
    return true;
  }, []);

  const videoCallbackRef = useCallback(
    (node) => {
      videoRef.current = node;
      if (node && streamRef.current) {
        attachStream();
      }
    },
    [attachStream]
  );

  useEffect(() => {
    if (!stream) return;
    attachStream();
    const retries = [100, 400, 1000].map((ms) =>
      setTimeout(() => attachStream(), ms)
    );
    return () => retries.forEach(clearTimeout);
  }, [stream, attachStream]);

  const startCamera = useCallback(async (existingStream) => {
    setError(null);
    try {
      const mediaStream =
        existingStream ||
        (await navigator.mediaDevices.getUserMedia({
          video: {
            facingMode: "user",
            width: { ideal: 1280 },
            height: { ideal: 720 },
          },
          audio: false,
        }));
      streamRef.current = mediaStream;
      setStream(mediaStream);
      setActive(true);
      return true;
    } catch (err) {
      setError(
        err.name === "NotAllowedError"
          ? "Camera permission denied. Allow camera access to start the interview."
          : "Could not access camera. Please connect a webcam."
      );
      setActive(false);
      return false;
    }
  }, []);

  const stopCamera = useCallback(() => {
    streamRef.current?.getTracks().forEach((t) => t.stop());
    streamRef.current = null;
    setStream(null);
    if (videoRef.current) {
      videoRef.current.srcObject = null;
    }
    setActive(false);
  }, []);

  useEffect(() => () => stopCamera(), [stopCamera]);

  return { videoRef: videoCallbackRef, active, error, startCamera, stopCamera, attachStream };
}
