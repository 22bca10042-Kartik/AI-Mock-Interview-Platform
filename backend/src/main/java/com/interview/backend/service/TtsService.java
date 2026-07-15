package com.interview.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Text-to-speech for live video interviewer.
 * Uses Google Translate TTS (real MP3 browsers can play). Gemini TTS is optional fallback.
 */
@Service
public class TtsService {

    private static final Logger log = LoggerFactory.getLogger(TtsService.class);
    private static final int CHUNK = 160;
    private static final Pattern RATE = Pattern.compile("rate=(\\d+)", Pattern.CASE_INSENSITIVE);

    @Value("${gemini.api.key:}")
    private String geminiApiKey;

    @Autowired
    private RestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    public record TtsAudio(byte[] bytes, String contentType) {}

    public TtsAudio synthesize(String text) {
        if (text == null || text.isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Nothing to speak");
        }
        String cleaned = text.trim().replaceAll("\\s+", " ");
        if (cleaned.length() > 900) {
            cleaned = cleaned.substring(0, 900);
        }

        // Prefer MP3 — browsers play this reliably after camera/fullscreen
        try {
            TtsAudio mp3 = synthesizeViaGoogleTranslate(cleaned);
            if (mp3 != null && mp3.bytes().length > 500) {
                log.info("TTS via Google Translate, bytes={}", mp3.bytes().length);
                return mp3;
            }
        } catch (Exception e) {
            log.warn("Google Translate TTS failed: {}", e.getMessage());
        }

        if (geminiApiKey != null && !geminiApiKey.isBlank()) {
            try {
                TtsAudio gemini = synthesizeViaGemini(cleaned);
                if (gemini != null && gemini.bytes().length > 0) {
                    log.info("TTS via Gemini, type={}, bytes={}", gemini.contentType(), gemini.bytes().length);
                    return gemini;
                }
            } catch (Exception e) {
                log.warn("Gemini TTS failed: {}", e.getMessage());
            }
        }

        throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "Could not generate interviewer speech audio");
    }

    private TtsAudio synthesizeViaGemini(String text) throws Exception {
        String url = "https://generativelanguage.googleapis.com/v1beta/models/"
                + "gemini-2.5-flash-preview-tts:generateContent?key=" + geminiApiKey.trim();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("contents", List.of(Map.of(
                "parts", List.of(Map.of("text", text))
        )));
        body.put("generationConfig", Map.of(
                "responseModalities", List.of("AUDIO"),
                "speechConfig", Map.of(
                        "voiceConfig", Map.of(
                                "prebuiltVoiceConfig", Map.of("voiceName", "Kore")
                        )
                )
        ));

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> response = restTemplate.exchange(
                url, HttpMethod.POST, new HttpEntity<>(body, headers), String.class);

        JsonNode root = objectMapper.readTree(response.getBody());
        JsonNode inline = root.path("candidates").path(0).path("content").path("parts").path(0).path("inlineData");
        String b64 = inline.path("data").asText(null);
        String mime = inline.path("mimeType").asText("");
        if (b64 == null || b64.isBlank()) {
            return null;
        }
        byte[] raw = Base64.getDecoder().decode(b64);

        // Gemini returns raw PCM (L16) — wrap as WAV so <audio> can play it
        if (mime.toLowerCase(Locale.ROOT).contains("l16")
                || mime.toLowerCase(Locale.ROOT).contains("pcm")
                || !mime.toLowerCase(Locale.ROOT).contains("mpeg")) {
            int rate = 24000;
            Matcher m = RATE.matcher(mime);
            if (m.find()) {
                rate = Integer.parseInt(m.group(1));
            }
            return new TtsAudio(pcmToWav(raw, rate, 1, 16), "audio/wav");
        }
        return new TtsAudio(raw, mime.isBlank() ? "audio/mpeg" : mime);
    }

    private TtsAudio synthesizeViaGoogleTranslate(String text) throws Exception {
        // Single request when short enough — concatenating MP3 frames is unreliable
        List<String> parts = splitForTts(text);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        for (String part : parts) {
            String q = URLEncoder.encode(part, StandardCharsets.UTF_8);
            String url = "https://translate.google.com/translate_tts?ie=UTF-8&client=tw-ob&tl=en&q=" + q;
            HttpHeaders headers = new HttpHeaders();
            headers.set(HttpHeaders.USER_AGENT,
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
                            + "(KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36");
            headers.set(HttpHeaders.REFERER, "https://translate.google.com/");
            headers.setAccept(List.of(MediaType.APPLICATION_OCTET_STREAM, MediaType.ALL));
            ResponseEntity<byte[]> res = restTemplate.exchange(
                    URI.create(url), HttpMethod.GET, new HttpEntity<>(headers), byte[].class);
            if (!res.getStatusCode().is2xxSuccessful() || res.getBody() == null || res.getBody().length < 100) {
                throw new IllegalStateException("Empty TTS chunk");
            }
            out.write(res.getBody());
            // Small pause between requests to avoid rate limits
            try { Thread.sleep(40); } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
        }
        byte[] bytes = out.toByteArray();
        if (bytes.length < 500) {
            throw new IllegalStateException("TTS audio too small");
        }
        return new TtsAudio(bytes, "audio/mpeg");
    }

    private List<String> splitForTts(String text) {
        List<String> out = new ArrayList<>();
        // Prefer sentence boundaries so speech sounds natural
        String[] sentences = text.split("(?<=[.!?])\\s+");
        StringBuilder buf = new StringBuilder();
        for (String s : sentences) {
            if (buf.length() + s.length() + 1 <= CHUNK) {
                if (buf.length() > 0) buf.append(' ');
                buf.append(s.trim());
            } else {
                if (buf.length() > 0) {
                    out.add(buf.toString());
                    buf.setLength(0);
                }
                if (s.length() <= CHUNK) {
                    buf.append(s.trim());
                } else {
                    int i = 0;
                    while (i < s.length()) {
                        int end = Math.min(i + CHUNK, s.length());
                        out.add(s.substring(i, end).trim());
                        i = end;
                    }
                }
            }
        }
        if (buf.length() > 0) out.add(buf.toString());
        if (out.isEmpty()) out.add(text);
        return out;
    }

    private byte[] pcmToWav(byte[] pcm, int sampleRate, int channels, int bitsPerSample) {
        int byteRate = sampleRate * channels * bitsPerSample / 8;
        int blockAlign = channels * bitsPerSample / 8;
        ByteBuffer header = ByteBuffer.allocate(44);
        header.order(ByteOrder.LITTLE_ENDIAN);
        header.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        header.putInt(36 + pcm.length);
        header.put("WAVE".getBytes(StandardCharsets.US_ASCII));
        header.put("fmt ".getBytes(StandardCharsets.US_ASCII));
        header.putInt(16);
        header.putShort((short) 1);
        header.putShort((short) channels);
        header.putInt(sampleRate);
        header.putInt(byteRate);
        header.putShort((short) blockAlign);
        header.putShort((short) bitsPerSample);
        header.put("data".getBytes(StandardCharsets.US_ASCII));
        header.putInt(pcm.length);

        byte[] wav = new byte[44 + pcm.length];
        System.arraycopy(header.array(), 0, wav, 0, 44);
        System.arraycopy(pcm, 0, wav, 44, pcm.length);
        return wav;
    }
}
