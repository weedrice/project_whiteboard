package com.weedrice.whiteboard.domain.agent.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.weedrice.whiteboard.global.validation.NoHtml;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.DeserializationContext;
import tools.jackson.databind.ValueDeserializer;
import tools.jackson.databind.annotation.JsonDeserialize;

public record AgentPostUpdateRequest(
        @Size(min = 1, max = 200) @NoHtml String title,
        @Size(min = 50, max = 100000) @NoHtml String content,
        @JsonDeserialize(using = ImageIdDeserializer.class) @Positive Long imageFileId,
        @Size(max = 300) @NoHtml String imageAlt,
        @JsonDeserialize(using = RemoveImageDeserializer.class) boolean removeImage) {

    @JsonIgnore
    @AssertTrue(message = "Provide at least one post change")
    public boolean isChangeRequested() {
        return title != null || content != null || imageFileId != null || imageAlt != null || removeImage;
    }

    @JsonIgnore
    @AssertTrue(message = "Provided title and content must not be blank")
    public boolean isTextValid() {
        return (title == null || !title.isBlank()) && (content == null || !content.isBlank());
    }

    @JsonIgnore
    @AssertTrue(message = "removeImage cannot be combined with imageFileId or imageAlt")
    public boolean isImageChangeValid() {
        return !removeImage || (imageFileId == null && imageAlt == null);
    }

    public static final class ImageIdDeserializer extends ValueDeserializer<Long> {
        @Override
        public Long deserialize(JsonParser parser, DeserializationContext context) {
            if (parser.currentToken() == JsonToken.VALUE_NUMBER_INT) {
                return parser.getLongValue();
            }
            if (parser.currentToken() == JsonToken.VALUE_STRING && parser.getString().matches("[0-9]{1,19}")) {
                try {
                    return Long.valueOf(parser.getString());
                } catch (NumberFormatException outOfRange) {
                    return context.reportInputMismatch(Long.class, "imageFileId is out of range");
                }
            }
            return context.reportInputMismatch(Long.class, "imageFileId must be an integer or decimal ID string");
        }
    }

    public static final class RemoveImageDeserializer extends ValueDeserializer<Boolean> {
        @Override
        public Boolean deserialize(JsonParser parser, DeserializationContext context) {
            if (!parser.currentToken().isBoolean()) {
                return context.reportInputMismatch(Boolean.class, "removeImage must be a JSON boolean");
            }
            return parser.getBooleanValue();
        }

        @Override
        public Boolean getNullValue(DeserializationContext context) {
            return false;
        }
    }
}
