package com.weedrice.whiteboard.domain.post.dto;

import com.weedrice.whiteboard.domain.file.service.FileService;
import com.weedrice.whiteboard.domain.file.support.FileUrlResolver;
import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import org.jsoup.Jsoup;
import org.jsoup.nodes.Element;

import java.util.Objects;

/** An omitted text field retains its stored value. Only the server chooses the image being edited. */
public record AgentPostEdit(String title, String contents, Long imageFileId, String imageAlt, boolean removeImage) {

    public boolean changesImage() {
        return imageFileId != null || imageAlt != null || removeImage;
    }

    public String renderContents(String original, Long previousImageId) {
        var document = Jsoup.parseBodyFragment(Objects.toString(original, ""));
        document.outputSettings().prettyPrint(false);
        var body = document.body();
        if (changesImage()) {
            var previous = body.select("img[src]").stream()
                    .filter(img -> previousImageId != null && previousImageId.equals(
                            FileService.extractInternalContentFileIdFromUrl(img.attr("src"))))
                    .toList();
            if (previousImageId != null && previous.isEmpty()) {
                throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
            }
            if (removeImage) {
                previous.forEach(AgentPostEdit::removeImageElement);
            } else if (imageFileId != null) {
                previous.forEach(AgentPostEdit::removeImageElement);
                body.prependElement("p").appendElement("img")
                        .attr("src", FileUrlResolver.resolve(imageFileId))
                        .attr("alt", Objects.toString(imageAlt, "").strip()).attr("loading", "lazy");
            } else {
                if (previous.isEmpty()) {
                    throw new BusinessException(ErrorCode.INVALID_INPUT_VALUE);
                }
                previous.forEach(img -> img.attr("alt", imageAlt.strip()));
            }
        }
        if (contents != null) {
            // The edit contains just the text. Retain the images, including those in older rich posts.
            var images = body.select("img").stream().map(Element::clone).toList();
            body.empty();
            images.forEach(image -> body.appendElement("p").appendChild(image));
            body.append(contents);
        }
        return body.html();
    }

    private static void removeImageElement(Element image) {
        Element parent = image.parent();
        image.remove();
        if (parent != null && parent.is("p") && parent.childrenSize() == 0 && !parent.hasText()) {
            parent.remove();
        }
    }
}
