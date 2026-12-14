package com.weedrice.whiteboard.domain.search.service;

import com.weedrice.whiteboard.domain.board.dto.BoardSummary;
import com.weedrice.whiteboard.domain.board.entity.Board;
import com.weedrice.whiteboard.domain.board.repository.BoardRepository;
import com.weedrice.whiteboard.domain.board.service.BoardAccessPolicy;
import com.weedrice.whiteboard.domain.comment.dto.CommentResponse;
import com.weedrice.whiteboard.domain.comment.repository.CommentRepository;
import com.weedrice.whiteboard.domain.comment.service.CommentSummaryAssembler;
import com.weedrice.whiteboard.domain.inquiry.legacy.InquiryLegacyWritePolicy;
import com.weedrice.whiteboard.domain.post.dto.PostSummary;
import com.weedrice.whiteboard.domain.post.entity.Post;
import com.weedrice.whiteboard.domain.post.repository.PostRepository;
import com.weedrice.whiteboard.domain.post.service.PostSummaryAssembler;
import com.weedrice.whiteboard.domain.search.dto.IntegratedSearchResponse;
import com.weedrice.whiteboard.domain.search.service.SearchDateRangeResolver.SearchDateRange;
import com.weedrice.whiteboard.domain.user.entity.User;
import com.weedrice.whiteboard.domain.user.dto.UserSummary;
import com.weedrice.whiteboard.domain.user.repository.UserRepository;
import com.weedrice.whiteboard.domain.user.service.UserBlockService;
import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class SearchPreviewReadService {
    private static final int SEARCH_PREVIEW_LIMIT = 5;
    private static final Sort COMMENT_PREVIEW_SORT = Sort.by(
            Sort.Order.desc("createdAt"),
            Sort.Order.desc("commentId"));

    private final UserRepository userRepository;
    private final PostRepository postRepository;
    private final CommentRepository commentRepository;
    private final BoardRepository boardRepository;
    private final BoardAccessPolicy boardAccessPolicy;
    private final InquiryLegacyWritePolicy inquiryLegacyWritePolicy;
    private final UserBlockService userBlockService;
    private final PostSummaryAssembler postSummaryAssembler;
    private final IntegratedSearchAssembler integratedSearchAssembler;
    private final SearchUserLookupPolicy searchUserLookupPolicy;
    private final CommentSummaryAssembler commentSummaryAssembler;

    public SearchReadResult<Page<PostSummary>> readSearchPosts(String keyword, String searchType, String boardUrl, String author,
            String from, String to, String period, int page, int size, Sort sort, Long currentUserId) {
        String canonicalKeyword = SearchRequestNormalizer.canonicalizeKeyword(keyword);
        String normalizedSearchType = SearchRequestNormalizer.normalizePostSearchType(searchType);
        String canonicalAuthor = SearchRequestNormalizer.canonicalizeOptionalAuthor(author);
        SearchDateRange dateRange = SearchDateRangeResolver.resolve(period, from, to);
        Pageable normalizedPageable = SearchRequestNormalizer.normalizePostSearchPageable(page, size, sort);
        BoardSearchContext boardContext = resolveBoardSearchContext(boardUrl, currentUserId);

        List<Long> blockedUserIds = null;
        if (currentUserId != null) {
            blockedUserIds = boardContext.viewer() == null
                    ? userBlockService.getBlockedUserIdsEitherDirection(currentUserId)
                    : userBlockService.getBlockedUserIdsEitherDirectionForExistingUser(currentUserId);
        }
        Page<Post> postPage = postRepository.searchPosts(canonicalKeyword, normalizedSearchType,
                boardContext.boardUrl(), canonicalAuthor, dateRange.from(), dateRange.to(), blockedUserIds, boardContext.includeSecret(),
                currentUserId, normalizedPageable);

        return new SearchReadResult<>(postSummaryAssembler.assembleSearchPage(postPage, currentUserId),
                boardContext.includeInPopularKeywords());
    }

    public IntegratedSearchResponse integratedSearch(String keyword, Long currentUserId) {
        return integratedSearch(keyword, 0, SEARCH_PREVIEW_LIMIT, currentUserId);
    }

    public IntegratedSearchResponse integratedSearch(String keyword, int page, int size, Long currentUserId) {
        return integratedSearch(keyword, page, size, null, null, currentUserId);
    }

    public IntegratedSearchResponse integratedSearch(String keyword, int page, int size,
            Integer requestedPostPage, Integer requestedCommentPage, Long currentUserId) {
        String canonicalKeyword = SearchRequestNormalizer.canonicalizeKeyword(keyword);
        Pageable normalizedPageable = SearchRequestNormalizer.normalizePostSearchPageable(page, size, Sort.unsorted());
        Pageable previewPageable = PageRequest.of(
                normalizedPageable.getPageNumber(), normalizedPageable.getPageSize());
        Pageable postPreviewPageable = normalizeGroupPageable(requestedPostPage, previewPageable, Sort.unsorted());
        Pageable commentPreviewPageable = normalizeGroupPageable(requestedCommentPage, previewPageable,
                COMMENT_PREVIEW_SORT);

        List<Long> blockedUserIds = null;
        if (currentUserId != null) {
            blockedUserIds = userBlockService.getBlockedUserIdsEitherDirection(currentUserId);
        }

        Page<Post> postPage = postRepository.searchPostsByKeyword(canonicalKeyword,
                blockedUserIds, currentUserId, postPreviewPageable);
        Page<PostSummary> posts = postSummaryAssembler.assembleSearchPage(postPage, currentUserId);

        Page<CommentResponse> comments = commentSummaryAssembler.assemble(commentRepository
                .searchCommentsByKeyword(canonicalKeyword, blockedUserIds, currentUserId, commentPreviewPageable));

        Page<UserSummary> users = userRepository.searchUsersVisibleTo(canonicalKeyword, blockedUserIds, previewPageable)
                .map(UserSummary::from);

        Page<BoardSummary> boards = boardRepository
                .findByBoardNameContainingIgnoreCaseAndIsActiveTrueAndIsPublicTrueOrderBySortOrderAscBoardIdAsc(
                        canonicalKeyword,
                        previewPageable)
                .map(BoardSummary::from);

        return integratedSearchAssembler.assemble(posts, comments, users, boards, canonicalKeyword);
    }

    public IntegratedSearchResponse integratedSearch(String keyword, String searchType, String boardUrl, String author,
            String from, String to, String period, Sort sort, Long currentUserId) {
        return integratedSearch(keyword, searchType, boardUrl, author, from, to, period,
                0, SEARCH_PREVIEW_LIMIT, sort, currentUserId);
    }

    public IntegratedSearchResponse integratedSearch(String keyword, String searchType, String boardUrl, String author,
            String from, String to, String period, int page, int size, Sort sort, Long currentUserId) {
        return integratedSearch(keyword, searchType, boardUrl, author, from, to, period,
                page, size, null, null, sort, currentUserId);
    }

    public IntegratedSearchResponse integratedSearch(String keyword, String searchType, String boardUrl, String author,
            String from, String to, String period, int page, int size,
            Integer requestedPostPage, Integer requestedCommentPage, Sort sort, Long currentUserId) {
        return readFilteredSearch(keyword, searchType, boardUrl, author, from, to, period, page, size,
                requestedPostPage, requestedCommentPage, sort, currentUserId).response();
    }

    public SearchReadResult<IntegratedSearchResponse> readFilteredSearch(String keyword, String searchType,
            String boardUrl, String author, String from, String to, String period, int page, int size,
            Integer requestedPostPage, Integer requestedCommentPage, Sort sort, Long currentUserId) {
        String canonicalKeyword = SearchRequestNormalizer.canonicalizeKeyword(keyword);
        String normalizedSearchType = SearchRequestNormalizer.normalizePostSearchType(searchType);
        Pageable normalizedPageable = SearchRequestNormalizer.normalizePostSearchPageable(page, size, sort);
        Pageable previewPageable = PageRequest.of(
                normalizedPageable.getPageNumber(), normalizedPageable.getPageSize());
        Pageable postPreviewPageable = normalizeGroupPageable(requestedPostPage, previewPageable,
                normalizedPageable.getSort());
        Pageable commentPreviewPageable = normalizeGroupPageable(requestedCommentPage, previewPageable,
                COMMENT_PREVIEW_SORT);

        BoardSearchContext boardContext = resolveBoardSearchContext(boardUrl, currentUserId);

        List<Long> blockedUserIds = null;
        if (currentUserId != null) {
            blockedUserIds = boardContext.viewer() == null
                    ? userBlockService.getBlockedUserIdsEitherDirection(currentUserId)
                    : userBlockService.getBlockedUserIdsEitherDirectionForExistingUser(currentUserId);
        }

        SearchDateRange dateRange = SearchDateRangeResolver.resolve(period, from, to);
        String canonicalAuthor = SearchRequestNormalizer.canonicalizeOptionalAuthor(author);
        boolean hasPostOnlyFilters = hasPostOnlyFilters(normalizedSearchType, canonicalAuthor, period, from, to);
        Page<Post> postPage = postRepository.searchPosts(
                canonicalKeyword,
                normalizedSearchType,
                boardContext.boardUrl(),
                canonicalAuthor,
                dateRange.from(),
                dateRange.to(),
                blockedUserIds,
                boardContext.includeSecret(),
                currentUserId,
                postPreviewPageable);
        Page<PostSummary> posts = postSummaryAssembler.assembleSearchPage(postPage, currentUserId);

        Page<CommentResponse> comments = hasPostOnlyFilters
                ? Page.empty(commentPreviewPageable)
                : commentSummaryAssembler.assemble(commentRepository
                        .searchCommentsByKeyword(
                                canonicalKeyword,
                                boardContext.boardUrl(),
                                blockedUserIds,
                                boardContext.includeSecret(),
                                currentUserId,
                                commentPreviewPageable));

        boolean boardScoped = boardContext.boardUrl() != null;
        Page<UserSummary> users = hasPostOnlyFilters || boardScoped
                ? Page.empty(previewPageable)
                : userRepository.searchUsersVisibleTo(canonicalKeyword, blockedUserIds, previewPageable)
                        .map(UserSummary::from);

        Page<BoardSummary> boards = hasPostOnlyFilters || boardScoped
                ? Page.empty(previewPageable)
                : boardRepository
                        .findByBoardNameContainingIgnoreCaseAndIsActiveTrueAndIsPublicTrueOrderBySortOrderAscBoardIdAsc(
                                canonicalKeyword,
                                previewPageable)
                        .map(BoardSummary::from);

        return new SearchReadResult<>(integratedSearchAssembler.assemble(posts, comments, users, boards, canonicalKeyword),
                boardContext.includeInPopularKeywords());
    }

    private Pageable normalizeGroupPageable(Integer requestedPage, Pageable fallback, Sort sort) {
        int page = requestedPage == null ? fallback.getPageNumber() : requestedPage;
        Pageable normalized = SearchRequestNormalizer.normalizePostSearchPageable(page, fallback.getPageSize(),
                Sort.unsorted());
        return PageRequest.of(normalized.getPageNumber(), normalized.getPageSize(), sort);
    }

    private boolean hasPostOnlyFilters(String searchType, String canonicalAuthor, String period,
            String from, String to) {
        boolean nonDefaultSearchType = searchType != null
                && !searchType.isBlank()
                && !"TITLE_CONTENT".equalsIgnoreCase(searchType.trim());
        return nonDefaultSearchType
                || canonicalAuthor != null
                || (period != null && !period.isBlank())
                || (from != null && !from.isBlank())
                || (to != null && !to.isBlank());
    }

    private BoardSearchContext resolveBoardSearchContext(String boardUrl, Long currentUserId) {
        String canonicalBoardUrl = SearchRequestNormalizer.canonicalizeOptionalBoardUrl(boardUrl);
        if (canonicalBoardUrl == null) {
            return BoardSearchContext.global();
        }
        Board board = boardRepository.findByBoardUrl(canonicalBoardUrl)
                .orElseThrow(() -> new BusinessException(ErrorCode.BOARD_NOT_FOUND));
        User viewer = searchUserLookupPolicy.resolveOptional(currentUserId);
        BoardAccessPolicy.ReadAccess access = boardAccessPolicy.readAccess(board, viewer);
        if (!access.canReadBoard()) {
            throw new BusinessException(ErrorCode.BOARD_NOT_FOUND);
        }
        inquiryLegacyWritePolicy.requireBoardReadable(board, viewer);
        return new BoardSearchContext(
                canonicalBoardUrl,
                access.canViewSecretPosts(),
                viewer,
                SearchReadResult.includesBoardInPopularKeywords(board));
    }

    private record BoardSearchContext(
            String boardUrl,
            boolean includeSecret,
            User viewer,
            boolean includeInPopularKeywords) {
        static BoardSearchContext global() {
            return new BoardSearchContext(null, false, null, true);
        }
    }
}
