package com.interview.backend.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public class GeminiRequest {

    private List<Content> contents;

    public GeminiRequest(List<Content> contents) {
        this.contents = contents;
    }

    public List<Content> getContents() {
        return contents;
    }

    public void setContents(List<Content> contents) {
        this.contents = contents;
    }

    public static class Content {

        private List<Part> parts;

        public Content(List<Part> parts) {
            this.parts = parts;
        }

        public List<Part> getParts() {
            return parts;
        }

        public void setParts(List<Part> parts) {
            this.parts = parts;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class Part {

        private String text;

        @JsonProperty("inline_data")
        private InlineData inlineData;

        public Part(String text) {
            this.text = text;
        }

        public Part() {
        }

        public static Part fromText(String text) {
            return new Part(text);
        }

        public static Part fromAudio(String mimeType, String base64Data) {
            Part part = new Part();
            part.inlineData = new InlineData(mimeType, base64Data);
            return part;
        }

        public String getText() {
            return text;
        }

        public void setText(String text) {
            this.text = text;
        }

        public InlineData getInlineData() {
            return inlineData;
        }

        public void setInlineData(InlineData inlineData) {
            this.inlineData = inlineData;
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    public static class InlineData {

        @JsonProperty("mime_type")
        private String mimeType;

        private String data;

        public InlineData(String mimeType, String data) {
            this.mimeType = mimeType;
            this.data = data;
        }

        public InlineData() {
        }

        public String getMimeType() {
            return mimeType;
        }

        public void setMimeType(String mimeType) {
            this.mimeType = mimeType;
        }

        public String getData() {
            return data;
        }

        public void setData(String data) {
            this.data = data;
        }
    }
}