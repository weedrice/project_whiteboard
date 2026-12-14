package com.weedrice.whiteboard.domain.search.service;

import com.weedrice.whiteboard.domain.board.constant.BoardPolicyConstants;
import com.weedrice.whiteboard.domain.board.entity.Board;

/** Carries the search scope out of the read transaction for keyword recording. */
public record SearchReadResult<T>(T response, boolean includeInPopularKeywords) {

    public static boolean includesBoardInPopularKeywords(Board board) {
        return Boolean.TRUE.equals(board.getIsActive())
                && Boolean.TRUE.equals(board.getIsListed())
                && !BoardPolicyConstants.INQUIRY_BOARD_URL.equalsIgnoreCase(board.getBoardUrl());
    }
}
