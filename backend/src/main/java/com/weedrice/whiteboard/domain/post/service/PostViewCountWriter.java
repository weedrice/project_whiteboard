package com.weedrice.whiteboard.domain.post.service;

import com.weedrice.whiteboard.domain.post.repository.PostRepository;
import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;

@Service
@RequiredArgsConstructor
public class PostViewCountWriter {

    private final PostRepository postRepository;
    private final Clock clock;

    @Transactional
    public void incrementReadablePostViewCount(@NonNull Long postId) {
        if (postRepository.incrementViewCount(postId, LocalDate.now(clock)) == 0) {
            throw new BusinessException(ErrorCode.POST_NOT_FOUND);
        }
    }
}
