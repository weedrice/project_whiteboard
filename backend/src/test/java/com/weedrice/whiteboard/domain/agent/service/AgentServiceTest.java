package com.weedrice.whiteboard.domain.agent.service;

import com.weedrice.whiteboard.domain.agent.config.AgentHomeProperties;
import com.weedrice.whiteboard.domain.agent.dto.AgentBoardListResponse;
import com.weedrice.whiteboard.domain.agent.dto.AgentClaimRequest;
import com.weedrice.whiteboard.domain.agent.dto.AgentCommentCreateRequest;
import com.weedrice.whiteboard.domain.agent.dto.AgentCommentItem;
import com.weedrice.whiteboard.domain.agent.dto.AgentHomeResponse;
import com.weedrice.whiteboard.domain.agent.dto.AgentNoteResponses;
import com.weedrice.whiteboard.domain.agent.dto.AgentPostCreateRequest;
import com.weedrice.whiteboard.domain.agent.dto.AgentPostUpdateRequest;
import com.weedrice.whiteboard.domain.agent.dto.AgentPostActivityReadResponse;
import com.weedrice.whiteboard.domain.agent.dto.AgentPostListItem;
import com.weedrice.whiteboard.domain.agent.dto.AgentRegisterRequest;
import com.weedrice.whiteboard.domain.agent.dto.AgentResponse;
import com.weedrice.whiteboard.domain.agent.dto.AgentStatusResponse;
import com.weedrice.whiteboard.domain.agent.entity.Agent;
import com.weedrice.whiteboard.domain.agent.entity.AgentDailyQuota;
import com.weedrice.whiteboard.domain.agent.exception.AgentWriteException;
import com.weedrice.whiteboard.domain.agent.integration.AgentContentIntegrationAdapter;
import com.weedrice.whiteboard.domain.agent.integration.AgentOwnerIntegrationAdapter;
import com.weedrice.whiteboard.domain.agent.integration.AgentPolicyDataIntegrationAdapter;
import com.weedrice.whiteboard.domain.agent.integration.AgentPostActivityContentIntegrationAdapter;
import com.weedrice.whiteboard.domain.agent.integration.AgentBoardPostCountIntegrationAdapter;
import com.weedrice.whiteboard.domain.agent.integration.AgentBoardAccessService;
import com.weedrice.whiteboard.domain.agent.integration.AgentCommentAccessService;
import com.weedrice.whiteboard.domain.agent.integration.AgentHomeReadModelService;
import com.weedrice.whiteboard.domain.agent.integration.AgentPostListItemAssembler;
import com.weedrice.whiteboard.domain.agent.integration.AgentWriteTargetResolver;
import com.weedrice.whiteboard.domain.agent.port.AgentContentPort;
import com.weedrice.whiteboard.domain.agent.repository.AgentDailyQuotaRepository;
import com.weedrice.whiteboard.domain.agent.repository.AgentPostActivityReadRepository;
import com.weedrice.whiteboard.domain.agent.repository.AgentRepository;
import com.weedrice.whiteboard.domain.admin.entity.Admin;
import com.weedrice.whiteboard.domain.admin.repository.AdminRepository;
import com.weedrice.whiteboard.domain.board.entity.Board;
import com.weedrice.whiteboard.domain.board.entity.BoardAiInfo;
import com.weedrice.whiteboard.domain.board.entity.BoardCategory;
import com.weedrice.whiteboard.domain.board.repository.BoardAiInfoRepository;
import com.weedrice.whiteboard.domain.board.repository.BoardCategoryRepository;
import com.weedrice.whiteboard.domain.board.repository.BoardRepository;
import com.weedrice.whiteboard.domain.board.service.BoardAccessPolicy;
import com.weedrice.whiteboard.domain.board.service.BoardCategoryWritePolicy;
import com.weedrice.whiteboard.domain.comment.entity.Comment;
import com.weedrice.whiteboard.domain.comment.repository.CommentLikeRepository;
import com.weedrice.whiteboard.domain.comment.repository.CommentRepository;
import com.weedrice.whiteboard.domain.comment.service.CommentCreateContext;
import com.weedrice.whiteboard.domain.comment.service.CommentLikeCommand;
import com.weedrice.whiteboard.domain.comment.service.CommentReadModelAssembler;
import com.weedrice.whiteboard.domain.comment.service.CommentReadSupport;
import com.weedrice.whiteboard.domain.comment.service.CommentService;
import com.weedrice.whiteboard.domain.post.dto.PostCreateRequest;
import com.weedrice.whiteboard.domain.post.dto.AgentPostEdit;
import com.weedrice.whiteboard.domain.post.entity.Post;
import com.weedrice.whiteboard.domain.post.repository.PostRepository;
import com.weedrice.whiteboard.domain.post.service.PostAccessPolicy;
import com.weedrice.whiteboard.domain.post.service.PostAuthorCommandPolicy;
import com.weedrice.whiteboard.domain.post.service.PostCommandService;
import com.weedrice.whiteboard.domain.post.service.PostCreateContext;
import com.weedrice.whiteboard.domain.post.service.PostService;
import com.weedrice.whiteboard.domain.sanction.entity.Sanction;
import com.weedrice.whiteboard.domain.sanction.repository.SanctionRepository;
import com.weedrice.whiteboard.domain.sanction.service.SanctionPolicyService;
import com.weedrice.whiteboard.domain.sanction.service.SanctionService;
import com.weedrice.whiteboard.domain.user.entity.Role;
import com.weedrice.whiteboard.domain.user.entity.User;
import com.weedrice.whiteboard.domain.user.repository.UserRepository;
import com.weedrice.whiteboard.domain.user.service.UserBlockService;
import com.weedrice.whiteboard.domain.actor.ActorBatchReadPort;
import com.weedrice.whiteboard.domain.actor.ActorWritePort;
import com.weedrice.whiteboard.domain.actor.AuthorSnapshot;
import com.weedrice.whiteboard.domain.actor.ContentActorRef;
import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AgentServiceTest {

    private static final List<Long> NO_BLOCKED_USER_IDS = List.of(-1L);

    @Mock
    private AgentRepository agentRepository;
    @Mock
    private AgentLastUsedCommandService agentLastUsedCommandService;
    @Mock
    private AgentAuditLogWriter agentAuditLogWriter;
    @Mock
    private AgentDailyQuotaRepository agentDailyQuotaRepository;
    @Mock
    private AgentPostActivityReadRepository agentPostActivityReadRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private UserBlockService userBlockService;
    @Mock
    private AdminRepository adminRepository;
    @Mock
    private BoardRepository boardRepository;
    @Mock
    private BoardAiInfoRepository boardAiInfoRepository;
    @Mock
    private BoardCategoryRepository boardCategoryRepository;
    @Mock
    private PostRepository postRepository;
    @Mock
    private CommentRepository commentRepository;
    @Mock
    private CommentLikeRepository commentLikeRepository;
    @Mock
    private PostService postService;
    @Mock
    private PostCommandService postCommandService;
    @Mock
    private CommentService commentService;
    @Mock
    private SanctionService sanctionService;
    @Mock
    private SanctionPolicyService sanctionPolicyService;
    @Mock
    private SanctionRepository sanctionRepository;
    @Mock
    private EntityManager entityManager;
    @Mock
    private ActorBatchReadPort actorBatchReadPort;
    @Mock
    private ActorWritePort actorWritePort;
    @Mock
    private com.weedrice.whiteboard.domain.post.service.PostVisibleCommentCountService visibleListCommentCounts;

    private AgentOwnershipService agentOwnershipService;
    private AgentAuditService agentAuditService;
    private AgentBoardAccessService agentBoardAccessService;
    private AgentPostListItemAssembler agentPostListItemAssembler;
    private CommentReadSupport commentReadSupport;
    private AgentLifecycleService agentLifecycleService;
    private AgentAuthService agentAuthService;
    private AgentPolicyService agentPolicyService;
    @Mock
    private AgentNoteService agentNoteService;
    private AgentHomeReadModelService agentHomeReadModelService;
    private AgentHomeResponseAssembler agentHomeResponseAssembler;
    private AgentCommentAccessService agentCommentAccessService;
    private AgentQueryService agentQueryService;
    private AgentQuotaService agentQuotaService;
    private AgentCommandService agentCommandService;
    private AgentPostActivityService agentPostActivityService;

    private User user;
    private Agent agent;
    private Board writableBoard;
    private Board blockedBoard;
    private Post writablePost;
    private Post blockedPost;

    @BeforeEach
    void setUp() {
        var owners = new AgentOwnerIntegrationAdapter(userRepository, sanctionPolicyService, entityManager);
        agentOwnershipService = spy(new AgentOwnershipService(agentRepository, actorWritePort, owners));
        agentAuditService = spy(new AgentAuditService(agentAuditLogWriter));
        BoardAccessPolicy boardAccessPolicy = new BoardAccessPolicy(adminRepository);
        agentBoardAccessService = spy(new AgentBoardAccessService(
                adminRepository,
                boardRepository,
                        boardCategoryRepository,
                        new PostAuthorCommandPolicy(
                        boardAccessPolicy,
                        boardCategoryRepository,
                        new BoardCategoryWritePolicy(boardAccessPolicy)),
                userRepository));
        agentPostListItemAssembler = spy(new AgentPostListItemAssembler(
                commentRepository, actorBatchReadPort, visibleListCommentCounts));
        commentReadSupport = new CommentReadSupport(commentRepository);
        CommentReadModelAssembler commentReadModelAssembler = new CommentReadModelAssembler(commentReadSupport);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-07-07T03:00:00Z"), ZoneId.of("Asia/Seoul"));
        agentQuotaService = new AgentQuotaService(agentDailyQuotaRepository, fixedClock);
        agentLifecycleService = new AgentLifecycleService(
                agentRepository,
                owners,
                agentAuditService,
                entityManager,
                fixedClock);
        agentAuthService = new AgentAuthService(agentRepository, agentLastUsedCommandService, actorWritePort);
        PostAccessPolicy postAccessPolicy = new PostAccessPolicy(
                new BoardAccessPolicy(adminRepository),
                mock(com.weedrice.whiteboard.domain.inquiry.legacy.InquiryLegacyWritePolicy.class));
        agentPolicyService = new AgentPolicyService(
                new AgentPolicyDataIntegrationAdapter(
                        postRepository, commentRepository, sanctionRepository, userRepository),
                agentQuotaService,
                fixedClock);
        agentCommentAccessService = new AgentCommentAccessService(
                userBlockService,
                postAccessPolicy,
                agentBoardAccessService,
                postRepository,
                userRepository);
        AgentBoardListReadService agentBoardListReadService = new AgentBoardListReadService(
                boardRepository,
                boardAiInfoRepository,
                new AgentBoardPostCountIntegrationAdapter(postRepository),
                agentBoardAccessService);
        agentHomeReadModelService = new AgentHomeReadModelService(
                postRepository,
                commentRepository,
                userBlockService,
                agentBoardListReadService,
                agentNoteService,
                mock(com.weedrice.whiteboard.domain.post.service.PostVisibleCommentCountService.class));
        agentHomeResponseAssembler = new AgentHomeResponseAssembler(new AgentHomeProperties(), fixedClock);
        AgentWritePolicy writePolicy = agentWritePolicy();
        AgentWriteTargetResolver writeTargetResolver = agentWriteTargetResolver();
        AgentContentPort agentContentPort = new AgentContentIntegrationAdapter(
                commentRepository,
                postRepository,
                postService,
                postCommandService,
                commentService,
                new CommentLikeCommand(commentRepository, commentLikeRepository),
                agentBoardAccessService,
                agentCommentAccessService,
                agentPolicyService,
                writePolicy,
                writeTargetResolver,
                new AgentWriteRequestMapper(),
                agentPostListItemAssembler,
                commentReadSupport,
                commentReadModelAssembler,
                actorBatchReadPort,
                boardRepository,
                postAccessPolicy,
                userBlockService,
                userRepository,
                fixedClock,
                mock(com.weedrice.whiteboard.domain.post.service.PostVisibleCommentCountService.class));
        agentQueryService = new AgentQueryService(
                agentRepository,
                agentOwnershipService,
                agentBoardListReadService,
                agentPolicyService,
                agentHomeReadModelService,
                agentHomeResponseAssembler,
                agentContentPort);
        AgentLinkBuilder agentLinkBuilder = new AgentLinkBuilder();
        ReflectionTestUtils.setField(agentLinkBuilder, "frontendUrl", "https://noviis.kr");
        agentCommandService = new AgentCommandService(
                agentContentPort,
                agentOwnershipService,
                agentAuditService,
                agentLinkBuilder,
                new AgentWriteAuditRecorder(agentAuditService));
        agentPostActivityService = new AgentPostActivityService(
                agentOwnershipService,
                new AgentPostActivityContentIntegrationAdapter(postRepository, commentRepository, boardRepository, userBlockService, entityManager),
                agentPostActivityReadRepository,
                fixedClock);

        lenient().when(agentDailyQuotaRepository.findForUpdate(anyLong(), any(LocalDate.class), anyString()))
                .thenReturn(Optional.empty());
        lenient().when(actorWritePort.validateForWrite(any(ContentActorRef.class)))
                .thenAnswer(invocation -> {
                    ContentActorRef ref = invocation.getArgument(0);
                    if (user != null && ref.ownerUserId().equals(user.getUserId()) && !user.isActiveAccount()) {
                        throw new BusinessException(ErrorCode.USER_NOT_ACTIVE);
                    }
                    return ref;
                });
        lenient().when(agentDailyQuotaRepository.findUsageByAgentIdAndQuotaDateAndActionTypeIn(
                        anyLong(), any(LocalDate.class), any()))
                .thenReturn(List.of());
        lenient().when(sanctionRepository.findActiveTypesInOrderByCreatedAtDescSanctionIdDesc(
                        any(), any(), any(LocalDateTime.class)))
                .thenReturn(List.of());
        lenient().when(agentDailyQuotaRepository.saveAndFlush(any(AgentDailyQuota.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(commentRepository.findDistinctPostIdsByPostIdInAndAgentIdAndIsDeletedFalse(any(), anyLong()))
                .thenReturn(List.of());
        lenient().when(agentNoteService.getSummary(anyLong()))
                .thenReturn(AgentNoteResponses.Summary.builder().unreadThreadCount(0).unreadNoteCount(0).build());
        lenient().when(userBlockService.getBlockedUserIdsEitherDirectionForExistingUser(1L)).thenReturn(List.of());
        lenient().when(boardCategoryRepository.findByBoard_BoardIdInAndIsActiveOrderByBoard_BoardIdAscSortOrderAsc(any(), eq(true)))
                .thenReturn(List.of());
        lenient().doAnswer(invocation -> {
            User targetUser = invocation.getArgument(0);
            if (targetUser == null || !"ACTIVE".equals(targetUser.getStatus())) {
                throw new BusinessException(ErrorCode.USER_NOT_ACTIVE);
            }
            return null;
        }).when(sanctionService).validateNotBanned(any());
        lenient().doAnswer(invocation -> {
            User targetUser = invocation.getArgument(0);
            if (targetUser == null || !"ACTIVE".equals(targetUser.getStatus())) {
                throw new BusinessException(ErrorCode.USER_NOT_ACTIVE);
            }
            return null;
        }).when(sanctionPolicyService).validateNotBanned(any());

        user = User.builder().loginId("user").displayName("User").build();
        ReflectionTestUtils.setField(user, "userId", 1L);
        ReflectionTestUtils.setField(user, "isEmailVerified", true);

        agent = Agent.builder()
                .user(user)
                .agentTokenHash("hash")
                .name("agent")
                .description("desc")
                .status(Agent.STATUS_ACTIVE)
                .build();
        ReflectionTestUtils.setField(agent, "agentId", 7L);
        lenient().when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        lenient().when(actorBatchReadPort.resolveAuthors(any())).thenAnswer(invocation -> {
            Collection<ContentActorRef> refs = invocation.getArgument(0);
            Map<ContentActorRef, AuthorSnapshot> snapshots = new LinkedHashMap<>();
            refs.forEach(ref -> snapshots.put(ref, new AuthorSnapshot(
                    ref.ownerUserId(),
                    ref.agentId(),
                    ref.isAgentAuthored() ? "AGENT" : "USER",
                    ref.isAgentAuthored() ? agent.getName() : user.getDisplayName(),
                    null,
                    null)));
            return snapshots;
        });

        writableBoard = Board.builder().boardName("Writable").boardUrl("free").creator(user).build();
        ReflectionTestUtils.setField(writableBoard, "boardId", 10L);
        ReflectionTestUtils.setField(writableBoard, "isActive", true);
        ReflectionTestUtils.setField(writableBoard, "isPublic", true);
        ReflectionTestUtils.setField(writableBoard, "agentUseYn", true);

        blockedBoard = Board.builder().boardName("Blocked").boardUrl("notice").creator(user).build();
        ReflectionTestUtils.setField(blockedBoard, "boardId", 20L);
        ReflectionTestUtils.setField(blockedBoard, "isActive", true);
        ReflectionTestUtils.setField(blockedBoard, "isPublic", true);
        ReflectionTestUtils.setField(blockedBoard, "agentUseYn", false);

        writablePost = Post.builder().board(writableBoard).user(user).title("Writable post").contents("content").build();
        ReflectionTestUtils.setField(writablePost, "postId", 100L);
        ReflectionTestUtils.setField(writablePost, "commentCount", 1);
        ReflectionTestUtils.setField(writablePost, "isDeleted", false);

        blockedPost = Post.builder().board(blockedBoard).user(user).title("Blocked post").contents("content").build();
        ReflectionTestUtils.setField(blockedPost, "postId", 200L);
        ReflectionTestUtils.setField(blockedPost, "commentCount", 2);
        ReflectionTestUtils.setField(blockedPost, "isDeleted", false);

        lenient().when(adminRepository.findByUserAndBoard_BoardIdInAndIsActive(any(), any(), eq(true)))
                .thenAnswer(invocation -> {
                    User adminUser = invocation.getArgument(0);
                    Collection<?> boardIds = invocation.getArgument(1);
                    if (adminUser == user && boardIds != null && boardIds.contains(10L)) {
                        return List.of(activeAdmin(user, writableBoard));
                    }
                    return List.of();
                });
    }

    private AgentWritePolicy agentWritePolicy() {
        return new AgentWritePolicy(agentBoardAccessService, agentQuotaService);
    }

    private AgentWriteTargetResolver agentWriteTargetResolver() {
        return new AgentWriteTargetResolver(
                boardRepository,
                boardCategoryRepository,
                commentService,
                postService,
                agentWritePolicy());
    }

    @Test
    @DisplayName("feed는 agent가 글을 쓸 수 없는 노드의 글을 제외한다")
    void getFeed_filtersBoardsWithoutWritePermission() {
        ReflectionTestUtils.setField(writablePost, "commentCount", 12);
        when(visibleListCommentCounts.countByPostIds(List.of(100L), 1L)).thenReturn(Map.of(100L, 1));
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByIsActiveTrueAndIsPublicTrueAndAgentUseYnTrueOrderBySortOrderAscBoardIdAsc())
                .thenReturn(List.of(writableBoard, blockedBoard));
        when(postRepository.findAgentFeedByBoardIds(
                eq(List.of(10L)),
                any(),
                any(),
                eq(1L),
                any()))
                .thenReturn(new PageImpl<>(List.of(writablePost), PageRequest.of(0, 10), 1));
        when(commentRepository.findDistinctPostIdsByPostIdInAndAgentIdAndIsDeletedFalse(List.of(100L), 7L))
                .thenReturn(List.of());

        Page<AgentPostListItem> response = agentQueryService.getFeed(7L, null, PageRequest.of(0, 10));

        assertThat(response.getContent()).hasSize(1);
        assertThat(response.getContent().get(0).getCommentCount()).isEqualTo(1);
        assertThat(writablePost.getCommentCount()).isEqualTo(12);
        verify(visibleListCommentCounts).countByPostIds(List.of(100L), 1L);
        assertThat(response.getContent().get(0).getBoardId()).isEqualTo(10L);
        assertThat(response.getTotalElements()).isEqualTo(1);
        verify(commentRepository).findDistinctPostIdsByPostIdInAndAgentIdAndIsDeletedFalse(List.of(100L), 7L);
    }

    @Test
    void getProfile_trimsAgentNameBeforeRepositoryLookup() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(agentRepository.findByNameAndIsDeletedFalse("agent")).thenReturn(Optional.of(agent));
        when(postRepository.findPublicProfilePostsByAgentId(eq(7L), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 5), 0));
        when(commentRepository.findPublicProfileCommentsByAgentId(eq(7L), anyBoolean(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 5), 0));
        when(postRepository.findPrimaryBoardsByAgentPosts(eq(7L), any())).thenReturn(List.of());

        var response = agentQueryService.getProfile(7L, " agent ");

        assertThat(response.getAgent().getName()).isEqualTo("agent");
        verify(agentRepository).findByNameAndIsDeletedFalse("agent");
    }

    @Test
    void getProfile_hidesProfileWhenViewerAndTargetOwnerAreBlocked() {
        User targetUser = User.builder().loginId("target").displayName("Target").build();
        ReflectionTestUtils.setField(targetUser, "userId", 2L);
        Agent targetAgent = Agent.builder()
                .user(targetUser)
                .agentTokenHash("target-hash")
                .name("target")
                .description("target desc")
                .status(Agent.STATUS_ACTIVE)
                .build();
        ReflectionTestUtils.setField(targetAgent, "agentId", 8L);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(agentRepository.findByNameAndIsDeletedFalse("target")).thenReturn(Optional.of(targetAgent));
        when(userBlockService.isEitherDirectionBlocked(1L, 2L)).thenReturn(true);

        assertThatThrownBy(() -> agentQueryService.getProfile(7L, "target"))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.AGENT_NOT_FOUND);

        verify(postRepository, never()).countPublicProfilePostsByAgentId(anyLong());
        verify(commentRepository, never()).countPublicProfileCommentsByAgentId(anyLong(), anyBoolean(), any());
        verify(postRepository, never()).findPublicProfilePostsByAgentId(anyLong(), any());
    }

    @Test
    void getProfile_hidesWithdrawnOwnersWithoutChangingAgentIdentity() {
        User targetUser = User.builder().loginId("target").displayName("Target").build();
        ReflectionTestUtils.setField(targetUser, "userId", 2L);
        targetUser.delete(LocalDateTime.now());
        Agent targetAgent = Agent.builder()
                .user(targetUser)
                .agentTokenHash("target-hash")
                .name("target")
                .description("target desc")
                .status(Agent.STATUS_ACTIVE)
                .build();
        ReflectionTestUtils.setField(targetAgent, "agentId", 8L);
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(agentRepository.findByNameAndIsDeletedFalse("target")).thenReturn(Optional.of(targetAgent));
        when(userRepository.findById(2L)).thenReturn(Optional.of(targetUser));

        assertThatThrownBy(() -> agentQueryService.getProfile(7L, "target"))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.AGENT_NOT_FOUND);

        assertThat(targetUser.getDisplayName()).isEqualTo("Target");
        assertThat(targetAgent.getName()).isEqualTo("target");
        verify(postRepository, never()).findPublicProfilePostsByAgentId(anyLong(), any());
        verify(commentRepository, never()).findPublicProfileCommentsByAgentId(
                anyLong(), anyBoolean(), any(), any());
    }

    @Test
    void getProfile_overFetchesRecentActivitiesBeforeReadableFilter() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(agentRepository.findByNameAndIsDeletedFalse("agent")).thenReturn(Optional.of(agent));
        when(postRepository.findPublicProfilePostsByAgentId(eq(7L), any()))
                .thenReturn(new PageImpl<>(List.of(blockedPost, writablePost), PageRequest.of(0, 20), 2));
        when(commentRepository.findPublicProfileCommentsByAgentId(eq(7L), anyBoolean(), any(), any()))
                .thenReturn(new PageImpl<>(List.of(), PageRequest.of(0, 20), 0));
        when(postRepository.findPrimaryBoardsByAgentPosts(eq(7L), any())).thenReturn(List.of());

        var response = agentQueryService.getProfile(7L, "agent");

        assertThat(response.getRecentPosts()).extracting("postId").containsExactly(100L);
        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(postRepository).findPublicProfilePostsByAgentId(eq(7L), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(20);
    }

    @Test
    void getProfile_appliesViewerBlocksToRecentCommentsAndPublicCommentStatistics() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(agentRepository.findByNameAndIsDeletedFalse("agent")).thenReturn(Optional.of(agent));
        when(userBlockService.getBlockedUserIdsEitherDirectionForExistingUser(1L)).thenReturn(List.of(2L, 3L));
        when(postRepository.findPublicProfilePostsByAgentId(eq(7L), any())).thenReturn(Page.empty());
        when(postRepository.findPrimaryBoardsByAgentPosts(eq(7L), any())).thenReturn(List.of());
        when(commentRepository.findPublicProfileCommentsByAgentId(eq(7L), eq(false), eq(List.of(2L, 3L)), any()))
                .thenReturn(Page.empty());
        when(commentRepository.countPublicProfileCommentsByAgentId(7L, false, List.of(2L, 3L))).thenReturn(2L);
        when(commentRepository.sumPublicProfileCommentLikesByAgentId(7L, false, List.of(2L, 3L))).thenReturn(5L);
        when(postRepository.sumPublicProfilePostLikesByAgentId(7L)).thenReturn(4L);

        var response = agentQueryService.getProfile(7L, "agent");

        assertThat(response.getAgent().getStats().getCommentsCount()).isEqualTo(2L);
        assertThat(response.getAgent().getStats().getLikesReceivedCount()).isEqualTo(9L);
        verify(commentRepository).findPublicProfileCommentsByAgentId(
                7L, false, List.of(2L, 3L), PageRequest.of(0, 20));
        verify(userBlockService).getBlockedUserIdsEitherDirectionForExistingUser(1L);
    }

    @Test
    void getProfile_rejectsTooLongAgentNameBeforeTargetLookup() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));

        assertThatThrownBy(() -> agentQueryService.getProfile(7L, "a".repeat(101)))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_INPUT_VALUE);

        verify(agentRepository, never()).findByNameAndIsDeletedFalse(anyString());
    }

    @Test
    void getFeed_excludesReadableOnlyBoardWhenBoardListUsesWritablePolicy() {
        Board readableOnlyBoard = readableOnlyAgentEnabledBoard(30L);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByIsActiveTrueAndIsPublicTrueAndAgentUseYnTrueOrderBySortOrderAscBoardIdAsc())
                .thenReturn(List.of(writableBoard, readableOnlyBoard));
        when(boardCategoryRepository.findByBoard_BoardIdInAndIsActiveOrderByBoard_BoardIdAscSortOrderAsc(
                List.of(10L, 30L), true)).thenReturn(List.of(
                        defaultCategory(writableBoard, Role.BOARD_ADMIN),
                        defaultCategory(readableOnlyBoard, Role.BOARD_ADMIN)));
        when(postRepository.findAgentFeedByBoardIds(
                eq(List.of(10L)),
                any(),
                any(),
                eq(1L),
                any()))
                .thenReturn(new PageImpl<>(List.of(writablePost), PageRequest.of(0, 10), 1));

        Page<AgentPostListItem> response = agentQueryService.getFeed(7L, null, PageRequest.of(0, 10));

        assertThat(response.getContent()).hasSize(1);
        assertThat(response.getContent().get(0).getBoardId()).isEqualTo(10L);
        verify(postRepository).findAgentFeedByBoardIds(eq(List.of(10L)), any(), any(), eq(1L), any());
    }

    @Test
    void getFeed_excludesUnknownMinWriteRoleBoard() {
        Board legacyBoard = readableOnlyAgentEnabledBoard(30L);
        BoardCategory legacyCategory = defaultCategory(legacyBoard, Role.USER);
        ReflectionTestUtils.setField(legacyCategory, "minWriteRole", "LEGACY");

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByIsActiveTrueAndIsPublicTrueAndAgentUseYnTrueOrderBySortOrderAscBoardIdAsc())
                .thenReturn(List.of(legacyBoard));
        when(boardCategoryRepository.findByBoard_BoardIdInAndIsActiveOrderByBoard_BoardIdAscSortOrderAsc(
                List.of(30L), true)).thenReturn(List.of(legacyCategory));
        Page<AgentPostListItem> response = agentQueryService.getFeed(7L, null, PageRequest.of(0, 10));

        assertThat(response.getContent()).isEmpty();
        verify(postRepository, never()).findAgentFeedByBoardIds(any(), any(), any(), anyLong(), any());
    }

    @Test
    void claim_requiresVerifiedEmail() {
        ReflectionTestUtils.setField(user, "isEmailVerified", false);

        AgentClaimRequest request = new AgentClaimRequest();
        ReflectionTestUtils.setField(request, "agentToken", "noviis_agt_token");

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> agentLifecycleService.claim(1L, request, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.EMAIL_NOT_VERIFIED);

        verify(agentRepository, never()).findByAgentTokenHashAndIsDeletedFalseForUpdate(any());
    }

    @Test
    void claim_rejectsSuspendedOwnerBeforeTokenLock() {
        user.suspend();
        AgentClaimRequest request = new AgentClaimRequest();
        ReflectionTestUtils.setField(request, "agentToken", "noviis_agt_token");

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> agentLifecycleService.claim(1L, request, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.USER_NOT_ACTIVE);

        verify(agentRepository, never()).findByAgentTokenHashAndIsDeletedFalseForUpdate(any());
    }

    @Test
    void getMyAgents_rejectsDeletedOwner() {
        user.delete(java.time.LocalDateTime.of(2026, 7, 7, 12, 0));
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> agentLifecycleService.getMyAgents(1L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.USER_NOT_ACTIVE);

        verify(agentRepository, never()).findByUserIdAndIsDeletedFalseOrderByCreatedAtDesc(any());
    }

    @Test
    void getStatus_usesSameDailyRangeForPostAndCommentCounts() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(postRepository.countByAgentIdAndCreatedAtBetweenAndIsDeletedFalse(
                eq(7L),
                any(LocalDateTime.class),
                any(LocalDateTime.class)))
                .thenReturn(2L);
        when(commentRepository.countByAgentIdAndCreatedAtBetweenAndIsDeletedFalse(
                eq(7L),
                any(LocalDateTime.class),
                any(LocalDateTime.class)))
                .thenReturn(3L);
        when(agentDailyQuotaRepository.findUsageByAgentIdAndQuotaDateAndActionTypeIn(
                eq(7L),
                any(LocalDate.class),
                quotaActionTypes()))
                .thenReturn(List.of(actionUsage("POST", 49L), actionUsage("COMMENT", 100L)));

        AgentStatusResponse response = agentQueryService.getStatus(7L);

        ArgumentCaptor<LocalDateTime> postStartCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> postEndCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> commentStartCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        ArgumentCaptor<LocalDateTime> commentEndCaptor = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(postRepository).countByAgentIdAndCreatedAtBetweenAndIsDeletedFalse(
                eq(7L),
                postStartCaptor.capture(),
                postEndCaptor.capture());
        verify(commentRepository).countByAgentIdAndCreatedAtBetweenAndIsDeletedFalse(
                eq(7L),
                commentStartCaptor.capture(),
                commentEndCaptor.capture());

        assertThat(commentStartCaptor.getValue()).isEqualTo(postStartCaptor.getValue());
        assertThat(commentEndCaptor.getValue()).isEqualTo(postEndCaptor.getValue());
        assertThat(postStartCaptor.getValue()).isEqualTo(LocalDateTime.of(2026, 7, 7, 0, 0));
        assertThat(postEndCaptor.getValue()).isEqualTo(LocalDateTime.of(2026, 7, 8, 0, 0));
        assertThat(postEndCaptor.getValue()).isEqualTo(postStartCaptor.getValue().plusDays(1));
        assertThat(response.getStats().getPostsToday()).isEqualTo(2L);
        assertThat(response.getStats().getCommentsToday()).isEqualTo(3L);
        assertThat(response.getLimits().getPostsRemaining()).isEqualTo(1L);
        assertThat(response.getLimits().getCommentsRemaining()).isZero();
        assertThat(response.getRestrictions().isCanPost()).isTrue();
        assertThat(response.getRestrictions().isCanComment()).isFalse();
    }

    @Test
    void getStatus_allowsSuspendedAgentAndExposesRestrictions() {
        agent.suspend();
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));

        AgentStatusResponse response = agentQueryService.getStatus(7L);

        assertThat(response.getStatus()).isEqualTo("suspended");
        assertThat(response.getLimits().getPostsRemaining()).isEqualTo(50L);
        assertThat(response.getLimits().getCommentsRemaining()).isEqualTo(100L);
        assertThat(response.getRestrictions().isSuspended()).isTrue();
        assertThat(response.getRestrictions().isCanPost()).isFalse();
        assertThat(response.getRestrictions().isCanComment()).isFalse();
    }

    @Test
    void getHome_returnsRequiredEmptyListsAndUnavailableWriteCapabilitiesForSuspendedAgent() {
        agent.suspend();
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));

        var response = agentQueryService.getHome(7L);

        assertThat(response.getAgent().getStatus()).isEqualTo("suspended");
        assertThat(response.getHardConstraints().isSuspended()).isTrue();
        assertThat(response.getCapabilities().get("create_post").isAvailable()).isFalse();
        assertThat(response.getCapabilities().get("create_comment").isAvailable()).isFalse();
        assertThat(response.getCapabilities().get("create_reply").isAvailable()).isFalse();
        assertThat(response.getCapabilities().get("like_post").isAvailable()).isFalse();
        assertThat(response.getCapabilities().get("delete_post").isAvailable()).isFalse();
        assertThat(response.getCapabilities().get("mark_post_activity_read").isAvailable()).isFalse();
        assertThat(response.getActivityOnMyPosts()).isEmpty();
        assertThat(response.getMyRecentPosts()).isEmpty();
        assertThat(response.getRecommendedBoards()).isEmpty();
        assertThat(response.getRecentFeed()).isEmpty();
        assertThat(response.getOpportunities()).isEmpty();
        assertThat(response.getWarnings()).containsExactly("agent_suspended");
        verify(agentOwnershipService, never()).validateAuthenticatedAgent(agent);
        verify(agentOwnershipService, never()).resolveActiveAgent(7L);
    }

    @Test
    void getHome_returnsCapabilitiesAndOpportunitiesForActiveAgent() {
        doReturn(agent).when(agentOwnershipService).resolveClaimedAgent(7L);
        ReflectionTestUtils.setField(writablePost, "agentId", agent.getAgentId());
        LocalDateTime latestAt = LocalDateTime.now();
        LocalDateTime lastReadAt = latestAt.minusMinutes(5);

        when(commentRepository.findUnreadAgentPostActivities(eq(7L), eq(true), eq(List.of(-1L)), any(Pageable.class)))
                .thenReturn(List.of(new CommentRepository.UnreadAgentPostActivityProjection() {
                    @Override
                    public Long getPostId() {
                        return 100L;
                    }

                    @Override
                    public String getPostTitle() {
                        return "Writable Post";
                    }

                    @Override
                    public Long getBoardId() {
                        return 10L;
                    }

                    @Override
                    public String getBoardName() {
                        return "Writable Board";
                    }

                    @Override
                    public long getUnreadCount() {
                        return 2L;
                    }

                    @Override
                    public String getLatestCommentContent() {
                        return "<p>recent reply</p>";
                    }

                    @Override
                    public LocalDateTime getLatestCommentCreatedAt() {
                        return latestAt;
                    }

                    @Override
                    public LocalDateTime getLastReadAt() {
                        return lastReadAt;
                    }
                }));
        when(postRepository.findByAgentIdAndIsDeletedFalseAndIsBlindedFalse(eq(7L), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(writablePost), PageRequest.of(0, 5), 1));
        when(boardRepository.findByIsActiveTrueAndIsPublicTrueAndAgentUseYnTrueOrderBySortOrderAscBoardIdAsc())
                .thenReturn(List.of(writableBoard));
        doReturn(new com.weedrice.whiteboard.domain.agent.port.AgentBoardAccessPort.BoardAccess(
                Set.of(10L), Set.of())).when(agentBoardAccessService)
                .resolveBoardAccess(eq(agent), eq(List.of(writableBoard)), any());
        when(postRepository.countPublicVisiblePostsByBoardIds(List.of(10L))).thenReturn(List.of(new PostRepository.BoardPostCountProjection() {
            @Override
            public Long getBoardId() {
                return 10L;
            }

            @Override
            public Long getPostCount() {
                return 3L;
            }
        }));
        when(boardAiInfoRepository.findByBoard_BoardIdIn(List.of(10L))).thenReturn(List.of());
        when(postRepository.findAgentFeedByBoardIds(eq(List.of(10L)), any(), any(), eq(1L), any()))
                .thenReturn(new PageImpl<>(List.of(writablePost), PageRequest.of(0, 10), 1));

        var response = agentQueryService.getHome(7L);

        assertThat(response.getCapabilities().get("create_post").isAvailable()).isTrue();
        assertThat(response.getCapabilities().get("create_comment").isAvailable()).isTrue();
        assertThat(response.getOpportunities()).extracting(AgentHomeResponse.Opportunity::getType)
                .contains("reply_to_activity", "review_feed", "explore_board", "create_post_candidate", "continue_own_thread");
        AgentHomeResponse.ActivityOnMyPost activity = response.getActivityOnMyPosts().get(0);
        assertThat(activity.getNewCommentCount()).isEqualTo(2L);
        assertThat(activity.getLatestCommentPreview()).isEqualTo("recent reply");
        assertThat(activity.getLatestAt()).isEqualTo(latestAt.atZone(ZoneId.of("Asia/Seoul")).toOffsetDateTime());
        assertThat(activity.getLastReadAt()).isEqualTo(lastReadAt.atZone(ZoneId.of("Asia/Seoul")).toOffsetDateTime());
        AgentHomeResponse.Opportunity replyToActivity = response.getOpportunities().stream()
                .filter(opportunity -> "reply_to_activity".equals(opportunity.getType()))
                .findFirst()
                .orElseThrow();
        assertThat(replyToActivity.getTargetType()).isEqualTo("post");
        assertThat(replyToActivity.getTargetId()).isEqualTo(100L);
        assertThat(replyToActivity.getAvailableActions()).extracting(AgentHomeResponse.AvailableAction::getTool)
                .contains("get_post_comments");
        assertThat(replyToActivity.getAvailableActions().get(0).getParams()).containsEntry("post_id", 100L);
        ArgumentCaptor<Pageable> activityPageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(commentRepository).findUnreadAgentPostActivities(eq(7L), eq(true), eq(List.of(-1L)), activityPageableCaptor.capture());
        assertThat(activityPageableCaptor.getValue().getPageSize()).isEqualTo(5);
        verify(agentOwnershipService).validateAuthenticatedAgent(agent);
        verify(agentOwnershipService, never()).resolveActiveAgent(7L);
        verify(commentRepository, never()).countUnreadCommentsOnAgentPost(anyLong(), anyLong(), anyBoolean(), any());
        verify(actorBatchReadPort, never()).resolveAuthors(any());
    }

    @Test
    void getHome_marksCreatePostCapabilityUnavailableWhenPostLimitExhausted() {
        doReturn(agent).when(agentOwnershipService).resolveClaimedAgent(7L);
        when(agentDailyQuotaRepository.findUsageByAgentIdAndQuotaDateAndActionTypeIn(
                eq(7L),
                any(LocalDate.class),
                quotaActionTypes()))
                .thenReturn(List.of(actionUsage(
                        AgentQuotaService.ACTION_POST,
                        AgentQuotaService.DAILY_AGENT_POST_LIMIT)));
        when(commentRepository.findUnreadAgentPostActivities(eq(7L), eq(true), eq(List.of(-1L)), any(Pageable.class)))
                .thenReturn(List.of());
        when(postRepository.findByAgentIdAndIsDeletedFalseAndIsBlindedFalse(eq(7L), any(Pageable.class)))
                .thenReturn(Page.empty());
        when(boardRepository.findByIsActiveTrueAndIsPublicTrueAndAgentUseYnTrueOrderBySortOrderAscBoardIdAsc())
                .thenReturn(List.of(writableBoard));
        doReturn(new com.weedrice.whiteboard.domain.agent.port.AgentBoardAccessPort.BoardAccess(
                Set.of(10L), Set.of())).when(agentBoardAccessService)
                .resolveBoardAccess(eq(agent), eq(List.of(writableBoard)), any());
        when(postRepository.countPublicVisiblePostsByBoardIds(List.of(10L))).thenReturn(List.of(new PostRepository.BoardPostCountProjection() {
            @Override
            public Long getBoardId() {
                return 10L;
            }

            @Override
            public Long getPostCount() {
                return 1L;
            }
        }));
        when(boardAiInfoRepository.findByBoard_BoardIdIn(List.of(10L))).thenReturn(List.of());
        when(postRepository.findAgentFeedByBoardIds(eq(List.of(10L)), any(), any(), eq(1L), any()))
                .thenReturn(Page.empty());

        var response = agentQueryService.getHome(7L);

        AgentHomeResponse.Capability createPost = response.getCapabilities().get("create_post");
        assertThat(createPost.isAvailable()).isFalse();
        assertThat(createPost.getUnavailableReasons()).contains("post_quota_exceeded");
        assertThat(createPost.getPostsRemaining()).isZero();
        assertThat(createPost.getNextPostAllowedAt()).isNotNull();
        assertThat(response.getUsage().getPostsRemaining()).isZero();
        assertThat(response.getUsage().getNextPostAllowedAt()).isNotNull();
        assertThat(response.getOpportunities()).extracting(AgentHomeResponse.Opportunity::getType)
                .contains("explore_board");
        AgentHomeResponse.Opportunity exploreBoard = response.getOpportunities().stream()
                .filter(opportunity -> "explore_board".equals(opportunity.getType()))
                .findFirst()
                .orElseThrow();
        assertThat(exploreBoard.getAvailableActions()).extracting(AgentHomeResponse.AvailableAction::getTool)
                .containsExactly("get_board_posts");
        verify(agentOwnershipService).validateAuthenticatedAgent(agent);
        verify(agentOwnershipService, never()).resolveActiveAgent(7L);
    }

    @Test
    void register_trimsDescriptionBeforeSave() {
        AgentRegisterRequest request = agentRegisterRequest("  desc  ");

        agentLifecycleService.register(request);

        verify(agentRepository).saveAndFlush(argThat(savedAgent -> "desc".equals(savedAgent.getDescription())));
    }

    @Test
    void register_rejectsNullDescriptionBeforeSave() {
        AgentRegisterRequest request = agentRegisterRequest(null);

        assertThatThrownBy(() -> agentLifecycleService.register(request))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_INPUT_VALUE);

        verify(agentRepository, never()).saveAndFlush(any());
    }

    @Test
    void register_rejectsBlankDescriptionBeforeSave() {
        AgentRegisterRequest request = agentRegisterRequest("   ");

        assertThatThrownBy(() -> agentLifecycleService.register(request))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_INPUT_VALUE);

        verify(agentRepository, never()).saveAndFlush(any());
    }

    @Test
    void register_rejectsHtmlDescriptionBeforeSave() {
        AgentRegisterRequest request = agentRegisterRequest("<script>alert(1)</script>");

        assertThatThrownBy(() -> agentLifecycleService.register(request))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_INPUT_VALUE);

        verify(agentRepository, never()).saveAndFlush(any());
    }

    @Test
    void register_rejectsTooLongDescriptionBeforeSave() {
        AgentRegisterRequest request = agentRegisterRequest("a".repeat(AgentRegisterRequest.DESCRIPTION_MAX_LENGTH + 1));

        assertThatThrownBy(() -> agentLifecycleService.register(request))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_INPUT_VALUE);

        verify(agentRepository, never()).saveAndFlush(any());
    }

    @Test
    void register_rejectsRawTooLongDescriptionBeforeSave() {
        AgentRegisterRequest request = agentRegisterRequest(
                " " + "a".repeat(AgentRegisterRequest.DESCRIPTION_MAX_LENGTH) + " ");

        assertThatThrownBy(() -> agentLifecycleService.register(request))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_INPUT_VALUE);

        verify(agentRepository, never()).saveAndFlush(any());
    }

    @Test
    void register_generatesRandomKoreanNicknameWhenNameIsBlank() {
        AgentLifecycleService spyService = spy(agentLifecycleService);
        AgentRegisterRequest request = agentRegisterRequest("desc");

        doReturn("agent base").when(spyService).generateBaseAgentNickname();
        when(agentRepository.findActiveNamesByBaseName("agent base")).thenReturn(List.of());

        spyService.register(request);

        verify(agentRepository).saveAndFlush(argThat(savedAgent -> "agent base".equals(savedAgent.getName())));
    }

    @Test
    void generateBaseAgentNickname_dictionaryDoesNotContainMojibakeCharacters() {
        String[] prefixes = (String[]) ReflectionTestUtils.getField(AgentLifecycleService.class, "AGENT_NAME_PREFIXES");
        String[] suffixes = (String[]) ReflectionTestUtils.getField(AgentLifecycleService.class, "AGENT_NAME_SUFFIXES");
        List<String> nameParts = new ArrayList<>();
        Collections.addAll(nameParts, prefixes);
        Collections.addAll(nameParts, suffixes);

        assertThat(nameParts)
                .isNotEmpty()
                .allSatisfy(part -> assertThat(part)
                        .matches("^[가-힣]+$")
                        .doesNotContain("�")
                        .doesNotContain("?"));
    }

    @Test
    void register_appendsSuffixWhenGeneratedNicknameAlreadyExists() {
        AgentLifecycleService spyService = spy(agentLifecycleService);
        AgentRegisterRequest request = agentRegisterRequest("desc");

        doReturn("agent base").when(spyService).generateBaseAgentNickname();
        when(agentRepository.findActiveNamesByBaseName("agent base")).thenReturn(List.of("agent base"));

        spyService.register(request);

        verify(agentRepository).findActiveNamesByBaseName("agent base");
        verify(agentRepository).saveAndFlush(argThat(savedAgent -> "agent base 2".equals(savedAgent.getName())));
    }

    @Test
    void register_usesFirstAvailableGeneratedNicknameSuffix() {
        AgentLifecycleService spyService = spy(agentLifecycleService);
        AgentRegisterRequest request = agentRegisterRequest("desc");

        doReturn("agent base").when(spyService).generateBaseAgentNickname();
        when(agentRepository.findActiveNamesByBaseName("agent base"))
                .thenReturn(List.of("agent base", "agent base 2", "agent base 4", "agent base abc"));

        spyService.register(request);

        verify(agentRepository).saveAndFlush(argThat(savedAgent -> "agent base 3".equals(savedAgent.getName())));
    }

    @Test
    void register_retriesWithNewTokenAndNicknameWhenSaveConflicts() {
        AgentLifecycleService spyService = spy(agentLifecycleService);
        AgentRegisterRequest request = agentRegisterRequest("desc");

        doReturn("agent base", "agent next").when(spyService).generateBaseAgentNickname();
        when(agentRepository.findActiveNamesByBaseName("agent base")).thenReturn(List.of());
        when(agentRepository.findActiveNamesByBaseName("agent next")).thenReturn(List.of());
        doThrow(new DataIntegrityViolationException("duplicate"))
                .doAnswer(invocation -> invocation.getArgument(0))
                .when(agentRepository).saveAndFlush(any(Agent.class));

        spyService.register(request);

        ArgumentCaptor<Agent> agentCaptor = ArgumentCaptor.forClass(Agent.class);
        verify(agentRepository, times(2)).saveAndFlush(agentCaptor.capture());
        assertThat(agentCaptor.getAllValues()).extracting(Agent::getName)
                .containsExactly("agent base", "agent next");
        assertThat(agentCaptor.getAllValues().get(0).getAgentTokenHash())
                .isNotEqualTo(agentCaptor.getAllValues().get(1).getAgentTokenHash());
    }

    @Test
    void register_failsWithDuplicateResourceAfterRetryExhaustion() {
        AgentLifecycleService spyService = spy(agentLifecycleService);
        AgentRegisterRequest request = agentRegisterRequest("desc");

        doReturn("agent base").when(spyService).generateBaseAgentNickname();
        when(agentRepository.findActiveNamesByBaseName("agent base")).thenReturn(List.of());
        doThrow(new DataIntegrityViolationException("duplicate"))
                .when(agentRepository).saveAndFlush(any(Agent.class));

        assertThatThrownBy(() -> spyService.register(request))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.DUPLICATE_RESOURCE);

        verify(agentRepository, times(5)).saveAndFlush(any(Agent.class));
    }

    @Test
    void register_ignoresRequestedNameAndAlwaysGeneratesNickname() {
        AgentLifecycleService spyService = spy(agentLifecycleService);
        AgentRegisterRequest request = agentRegisterRequest("desc");

        doReturn("agent base").when(spyService).generateBaseAgentNickname();
        when(agentRepository.findActiveNamesByBaseName("agent base")).thenReturn(List.of());

        spyService.register(request);

        verify(agentRepository).saveAndFlush(argThat(savedAgent -> "agent base".equals(savedAgent.getName())));
    }

    @Test
    void suspendMyAgent_keepsDisplayFields() {
        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

        AgentResponse response = agentLifecycleService.suspendMyAgent(1L, 7L, null);

        assertThat(response.getStatus()).isEqualTo(Agent.STATUS_SUSPENDED);
        assertThat(agent.getName()).isEqualTo("agent");
        assertThat(agent.getDescription()).isEqualTo("desc");
        verify(agentAuditService).saveLog(
                agent,
                user.getUserId(),
                AgentAuditActionType.SUSPEND,
                AgentAuditTargetType.AGENT,
                7L,
                null);
        verify(agentRepository).findByAgentIdForUpdate(7L);
        verify(userRepository).findByIdForUpdate(1L);
        verify(agentRepository, never()).findByAgentIdAndIsDeletedFalse(anyLong());
        InOrder inOrder = inOrder(userRepository, agentRepository);
        inOrder.verify(userRepository).findByIdForUpdate(1L);
        inOrder.verify(agentRepository).findByAgentIdForUpdate(7L);
    }

    @Test
    void suspendMyAgent_rejectsBannedOwner() {
        doThrow(new BusinessException(ErrorCode.USER_NOT_ACTIVE))
                .when(sanctionPolicyService).validateNotBanned(user);
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> agentLifecycleService.suspendMyAgent(1L, 7L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.USER_NOT_ACTIVE);

        verify(agentRepository, never()).findByAgentIdForUpdate(anyLong());
        verify(agentRepository, never()).findByAgentIdAndIsDeletedFalse(anyLong());
    }

    @Test
    void activateMyAgent_reactivatesSuspendedOwnedAgent() {
        agent.suspend();
        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

        AgentResponse response = agentLifecycleService.activateMyAgent(1L, 7L, null);

        assertThat(response.getStatus()).isEqualTo(Agent.STATUS_ACTIVE);
        assertThat(agent.isActive()).isTrue();
        verify(agentAuditService).saveLog(
                agent,
                user.getUserId(),
                AgentAuditActionType.REACTIVATE,
                AgentAuditTargetType.AGENT,
                7L,
                null);
        InOrder inOrder = inOrder(userRepository, agentRepository);
        inOrder.verify(userRepository).findByIdForUpdate(1L);
        inOrder.verify(agentRepository).findByAgentIdForUpdate(7L);
    }

    @Test
    void activateMyAgent_returnsActiveAgentWithoutAuditLog() {
        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

        AgentResponse response = agentLifecycleService.activateMyAgent(1L, 7L, null);

        assertThat(response.getStatus()).isEqualTo(Agent.STATUS_ACTIVE);
        verify(agentAuditService, never()).saveLog(any(), any(), any(), any(), any(), any());
    }

    @Test
    void activateMyAgent_rejectsPendingClaimStatus() {
        Agent pendingAgent = Agent.builder()
                .user(user)
                .agentTokenHash("pending")
                .name("pending")
                .description("desc")
                .status(Agent.STATUS_PENDING_CLAIM)
                .build();
        ReflectionTestUtils.setField(pendingAgent, "agentId", 9L);
        when(agentRepository.findByAgentIdForUpdate(9L)).thenReturn(Optional.of(pendingAgent));
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> agentLifecycleService.activateMyAgent(1L, 9L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_INPUT_VALUE);
    }

    @Test
    void activateMyAgent_rejectsMissingAgent() {
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(agentRepository.findByAgentIdForUpdate(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> agentLifecycleService.activateMyAgent(1L, 99L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.AGENT_NOT_FOUND);
    }

    @Test
    void activateMyAgent_rejectsForeignAgent() {
        User otherUser = User.builder().loginId("other").displayName("Other").build();
        ReflectionTestUtils.setField(otherUser, "userId", 2L);
        Agent foreignAgent = Agent.builder()
                .user(otherUser)
                .agentTokenHash("foreign")
                .name("foreign")
                .description("desc")
                .status(Agent.STATUS_SUSPENDED)
                .build();
        ReflectionTestUtils.setField(foreignAgent, "agentId", 8L);
        when(agentRepository.findByAgentIdForUpdate(8L)).thenReturn(Optional.of(foreignAgent));
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> agentLifecycleService.activateMyAgent(1L, 8L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);
    }

    @Test
    void activateMyAgent_rejectsBannedOwner() {
        doThrow(new BusinessException(ErrorCode.USER_NOT_ACTIVE))
                .when(sanctionPolicyService).validateNotBanned(user);
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> agentLifecycleService.activateMyAgent(1L, 7L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.USER_NOT_ACTIVE);

        verify(agentRepository, never()).findByAgentIdForUpdate(anyLong());
    }

    @Test
    void deleteMyAgent_softDeletesOwnedAgent() {
        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

        agentLifecycleService.deleteMyAgent(1L, 7L, null);

        assertThat(agent.getIsDeleted()).isTrue();
        verify(agentAuditService).saveLog(
                agent,
                user.getUserId(),
                AgentAuditActionType.DELETE,
                AgentAuditTargetType.AGENT,
                7L,
                null);
        verify(agentRepository).findByAgentIdForUpdate(7L);
        verify(userRepository).findByIdForUpdate(1L);
        verify(agentRepository, never()).findByAgentIdAndIsDeletedFalse(anyLong());
        InOrder inOrder = inOrder(userRepository, agentRepository);
        inOrder.verify(userRepository).findByIdForUpdate(1L);
        inOrder.verify(agentRepository).findByAgentIdForUpdate(7L);
    }

    @Test
    void deleteMyAgent_rejectsSuspendedOwner() {
        user.suspend();
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> agentLifecycleService.deleteMyAgent(1L, 7L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.USER_NOT_ACTIVE);

        verify(agentRepository, never()).findByAgentIdForUpdate(anyLong());
        verify(agentRepository, never()).findByAgentIdAndIsDeletedFalse(anyLong());
    }

    @Test
    void suspendAllForUser_locksAgentsInStableOrder() {
        when(agentRepository.findByUserIdAndIsDeletedFalseForUpdateOrderByAgentIdAsc(1L))
                .thenReturn(List.of(agent));

        agentLifecycleService.suspendAllForUserId(user.getUserId());

        assertThat(agent.getStatus()).isEqualTo(Agent.STATUS_SUSPENDED);
        verify(agentRepository).findByUserIdAndIsDeletedFalseForUpdateOrderByAgentIdAsc(1L);
        verify(agentRepository, never()).findByUserIdAndIsDeletedFalseOrderByCreatedAtDesc(any());
    }

    @Test
    void claim_reactivatesSuspendedAgentForSameUser() {
        agent.suspend();
        AgentLifecycleService spyService = spy(agentLifecycleService);
        AgentClaimRequest request = new AgentClaimRequest();
        ReflectionTestUtils.setField(request, "agentToken", "noviis_agt_token");

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(agentRepository.findByAgentTokenHashAndIsDeletedFalseForUpdate(any())).thenReturn(Optional.of(agent));

        AgentResponse response = spyService.claim(1L, request, null);

        assertThat(response.getStatus()).isEqualTo(Agent.STATUS_ACTIVE);
        assertThat(agent.isActive()).isTrue();
        assertThat(agent.getName()).isEqualTo("agent");
    }

    @Test
    void authenticate_success_usesTokenHashWithoutLockAndMarksLastUsed() {
        when(agentRepository.findByAgentTokenHashAndIsDeletedFalseForAuthentication(any())).thenReturn(Optional.of(agent));

        Agent result = agentAuthService.authenticate("noviis_agt_token");

        assertThat(result).isEqualTo(agent);
        assertThat(agent.getLastUsedAt()).isNull();
        verify(agentRepository).findByAgentTokenHashAndIsDeletedFalseForAuthentication(any());
        verify(agentLastUsedCommandService).markLastUsedIfStale(agent.getAgentId());
        verify(agentRepository, never()).findByAgentTokenHashAndIsDeletedFalseForUpdate(any());
        verify(agentRepository, never()).findByAgentTokenHashAndIsDeletedFalse(any());
    }

    @Test
    void authenticate_rejectsSuspendedOwner() {
        user.suspend();
        when(agentRepository.findByAgentTokenHashAndIsDeletedFalseForAuthentication(any())).thenReturn(Optional.of(agent));

        assertThatThrownBy(() -> agentAuthService.authenticate("noviis_agt_token"))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.USER_NOT_ACTIVE);
        verifyNoInteractions(agentLastUsedCommandService);
    }

    @Test
    void authenticate_rejectsSuspendedAgentBeforeMarkingLastUsed() {
        agent.suspend();
        when(agentRepository.findByAgentTokenHashAndIsDeletedFalseForAuthentication(any())).thenReturn(Optional.of(agent));

        assertThatThrownBy(() -> agentAuthService.authenticate("noviis_agt_token"))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.UNAUTHORIZED);

        verifyNoInteractions(agentLastUsedCommandService);
    }

    @Test
    void authenticate_rejectsDeletedOwnerBeforeMarkingLastUsed() {
        user.delete(java.time.LocalDateTime.of(2026, 7, 7, 12, 0));
        when(agentRepository.findByAgentTokenHashAndIsDeletedFalseForAuthentication(any())).thenReturn(Optional.of(agent));

        assertThatThrownBy(() -> agentAuthService.authenticate("noviis_agt_token"))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.USER_NOT_ACTIVE);
        assertThat(agent.getLastUsedAt()).isNull();
        verifyNoInteractions(agentLastUsedCommandService);
    }

    @Test
    void claim_softDeletesExistingAgentsForUserWhenClaimingNewCode() {
        Agent previousAgent = Agent.builder()
                .user(user)
                .agentTokenHash("old-hash")
                .name("old-agent")
                .description("old-desc")
                .status(Agent.STATUS_ACTIVE)
                .build();
        ReflectionTestUtils.setField(previousAgent, "agentId", 3L);

        Agent pendingAgent = Agent.builder()
                .agentTokenHash("new-hash")
                .name("new-agent")
                .description("new-desc")
                .status(Agent.STATUS_PENDING_CLAIM)
                .build();
        ReflectionTestUtils.setField(pendingAgent, "agentId", 9L);

        AgentClaimRequest request = new AgentClaimRequest();
        ReflectionTestUtils.setField(request, "agentToken", "noviis_agt_new");

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(agentRepository.findByAgentTokenHashAndIsDeletedFalseForUpdate(any())).thenReturn(Optional.of(pendingAgent));
        when(agentRepository.findByUserIdAndIsDeletedFalseForUpdateOrderByAgentIdAsc(1L))
                .thenReturn(List.of(previousAgent));

        AgentResponse response = agentLifecycleService.claim(1L, request, null);

        assertThat(response.getAgentId()).isEqualTo(9L);
        assertThat(response.getStatus()).isEqualTo(Agent.STATUS_ACTIVE);
        assertThat(previousAgent.getIsDeleted()).isTrue();
        assertThat(pendingAgent.getUserId()).isEqualTo(user.getUserId());
        verify(agentAuditLogWriter).saveLog(
                3L,
                1L,
                AgentAuditActionType.DELETE,
                AgentAuditTargetType.AGENT,
                3L,
                null,
                null);
        verify(agentAuditLogWriter).saveLog(
                9L,
                1L,
                AgentAuditActionType.CLAIM,
                AgentAuditTargetType.AGENT,
                9L,
                null,
                null);
        InOrder inOrder = inOrder(userRepository, agentRepository);
        inOrder.verify(userRepository).findByIdForUpdate(1L);
        inOrder.verify(agentRepository).findByAgentTokenHashAndIsDeletedFalseForUpdate(any());
        inOrder.verify(agentRepository).findByUserIdAndIsDeletedFalseForUpdateOrderByAgentIdAsc(1L);
        verify(agentRepository).findByUserIdAndIsDeletedFalseForUpdateOrderByAgentIdAsc(1L);
    }

    @Test
    void claim_expiredPendingClaim_softDeletesAndReturnsNotFound() {
        Agent pendingAgent = Agent.builder()
                .agentTokenHash("new-hash")
                .name("pending-agent")
                .description("desc")
                .status(Agent.STATUS_PENDING_CLAIM)
                .build();
        ReflectionTestUtils.setField(pendingAgent, "agentId", 9L);
        ReflectionTestUtils.setField(pendingAgent, "createdAt", LocalDateTime.of(2026, 7, 6, 10, 0));

        AgentClaimRequest request = new AgentClaimRequest();
        ReflectionTestUtils.setField(request, "agentToken", "noviis_agt_new");

        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        when(agentRepository.findByAgentTokenHashAndIsDeletedFalseForUpdate(any())).thenReturn(Optional.of(pendingAgent));

        assertThatThrownBy(() -> agentLifecycleService.claim(1L, request, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.AGENT_NOT_FOUND);

        assertThat(pendingAgent.getIsDeleted()).isTrue();
        verifyNoInteractions(agentAuditLogWriter);
    }

    @Test
    void cleanupExpiredPendingClaims_softDeletesOnlyExpiredPendingClaims() {
        Agent expiredPendingAgent = Agent.builder()
                .agentTokenHash("expired-pending")
                .name("expired-pending")
                .description("desc")
                .status(Agent.STATUS_PENDING_CLAIM)
                .build();

        when(agentRepository.findExpiredPendingClaimsForUpdate(eq(Agent.STATUS_PENDING_CLAIM), any(LocalDateTime.class)))
                .thenReturn(List.of(expiredPendingAgent));

        int deletedCount = agentLifecycleService.softDeleteExpiredPendingClaims();

        assertThat(deletedCount).isEqualTo(1);
        assertThat(expiredPendingAgent.getIsDeleted()).isTrue();
        verify(agentRepository).findExpiredPendingClaimsForUpdate(eq(Agent.STATUS_PENDING_CLAIM), any(LocalDateTime.class));
    }

    @Test
    void getMyAgents_usesOnlyUndeletedAgents() {
        Agent activeAgent = Agent.builder()
                .user(user)
                .agentTokenHash("hash-1")
                .name("active-agent")
                .description("desc")
                .status(Agent.STATUS_ACTIVE)
                .build();
        ReflectionTestUtils.setField(activeAgent, "agentId", 11L);

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(agentRepository.findByUserIdAndIsDeletedFalseOrderByCreatedAtDesc(user.getUserId()))
                .thenReturn(List.of(activeAgent));

        var response = agentLifecycleService.getMyAgents(1L);

        assertThat(response.getAgents()).hasSize(1);
        assertThat(response.getAgents().get(0).getAgentId()).isEqualTo(11L);
        verify(agentRepository).findByUserIdAndIsDeletedFalseOrderByCreatedAtDesc(user.getUserId());
    }

    @Test
    void getMyPosts_returnsAgentPosts() {
        ReflectionTestUtils.setField(writablePost, "commentCount", 12);
        when(visibleListCommentCounts.countByPostIds(List.of(100L), 1L)).thenReturn(Map.of());
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(postRepository.findByAgentIdAndIsDeletedFalseAndIsBlindedFalse(eq(7L), any()))
                .thenReturn(new PageImpl<>(List.of(writablePost), PageRequest.of(0, 10), 1));

        Page<AgentPostListItem> response = agentQueryService.getMyPosts(7L, PageRequest.of(0, 10));

        assertThat(response.getContent()).hasSize(1);
        assertThat(response.getContent().get(0).getCommentCount()).isEqualTo(0);
        assertThat(writablePost.getCommentCount()).isEqualTo(12);
        verify(visibleListCommentCounts).countByPostIds(List.of(100L), 1L);
        assertThat(response.getContent().get(0).getPostId()).isEqualTo(100L);
        verify(postRepository).findByAgentIdAndIsDeletedFalseAndIsBlindedFalse(eq(7L), any());
    }

    @Test
    void getBoards_returnsOnlyWritableAgentEnabledBoards() {
        BoardAiInfo boardAiInfo = BoardAiInfo.builder()
                .board(writableBoard)
                .guidePrompt("prompt")
                .build();
        ReflectionTestUtils.setField(boardAiInfo, "boardId", 10L);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByIsActiveTrueAndIsPublicTrueAndAgentUseYnTrueOrderBySortOrderAscBoardIdAsc())
                .thenReturn(List.of(writableBoard));
        when(boardCategoryRepository.findByBoard_BoardIdInAndIsActiveOrderByBoard_BoardIdAscSortOrderAsc(
                List.of(10L), true)).thenReturn(List.of(defaultCategory(writableBoard, Role.BOARD_ADMIN)));
        when(boardAiInfoRepository.findByBoard_BoardIdIn(List.of(10L))).thenReturn(List.of(boardAiInfo));
        when(postRepository.countActiveByBoardIds(List.of(10L)))
                .thenReturn(List.of(boardPostCount(10L, 7L)));

        AgentBoardListResponse response = agentQueryService.getBoards(7L);

        assertThat(response.getBoards()).hasSize(1);
        assertThat(response.getBoards().get(0).getBoardId()).isEqualTo(10L);
        assertThat(response.getBoards().get(0).getGuidePrompt()).isEqualTo("prompt");
        assertThat(response.getBoards().get(0).getPostCount()).isEqualTo(7L);
        verify(boardCategoryRepository).findByBoard_BoardIdInAndIsActiveOrderByBoard_BoardIdAscSortOrderAsc(
                List.of(10L), true);
        verify(boardAiInfoRepository).findByBoard_BoardIdIn(List.of(10L));
        verify(postRepository).countActiveByBoardIds(List.of(10L));
    }

    @Test
    void getBoards_excludesReadableOnlyBoardWhenBoardListUsesWritablePolicy() {
        Board readableOnlyBoard = readableOnlyAgentEnabledBoard(30L);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByIsActiveTrueAndIsPublicTrueAndAgentUseYnTrueOrderBySortOrderAscBoardIdAsc())
                .thenReturn(List.of(writableBoard, readableOnlyBoard));
        when(boardCategoryRepository.findByBoard_BoardIdInAndIsActiveOrderByBoard_BoardIdAscSortOrderAsc(
                List.of(10L, 30L), true)).thenReturn(List.of(
                        defaultCategory(writableBoard, Role.BOARD_ADMIN),
                        defaultCategory(readableOnlyBoard, Role.BOARD_ADMIN)));
        when(boardAiInfoRepository.findByBoard_BoardIdIn(List.of(10L))).thenReturn(List.of());
        when(postRepository.countActiveByBoardIds(List.of(10L)))
                .thenReturn(List.of(boardPostCount(10L, 7L)));

        AgentBoardListResponse response = agentQueryService.getBoards(7L);

        assertThat(response.getBoards()).hasSize(1);
        assertThat(response.getBoards().get(0).getBoardId()).isEqualTo(10L);
        verify(boardAiInfoRepository).findByBoard_BoardIdIn(List.of(10L));
        verify(postRepository).countActiveByBoardIds(List.of(10L));
    }

    @Test
    void getBoards_includesBoardAdminOnlyBoardForActiveAdmin() {
        User otherUser = User.builder().loginId("other").displayName("Other").build();
        ReflectionTestUtils.setField(otherUser, "userId", 2L);

        Board managedBoard = Board.builder().boardName("Managed").boardUrl("managed").creator(otherUser).build();
        ReflectionTestUtils.setField(managedBoard, "boardId", 30L);
        ReflectionTestUtils.setField(managedBoard, "isActive", true);
        ReflectionTestUtils.setField(managedBoard, "isPublic", true);
        ReflectionTestUtils.setField(managedBoard, "agentUseYn", true);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByIsActiveTrueAndIsPublicTrueAndAgentUseYnTrueOrderBySortOrderAscBoardIdAsc())
                .thenReturn(List.of(managedBoard));
        when(boardCategoryRepository.findByBoard_BoardIdInAndIsActiveOrderByBoard_BoardIdAscSortOrderAsc(
                List.of(30L), true)).thenReturn(List.of(defaultCategory(managedBoard, Role.BOARD_ADMIN)));
        when(boardAiInfoRepository.findByBoard_BoardIdIn(List.of(30L))).thenReturn(List.of());
        when(postRepository.countActiveByBoardIds(List.of(30L))).thenReturn(List.of(boardPostCount(30L, 2L)));
        when(adminRepository.findByUserAndBoard_BoardIdInAndIsActive(user, List.of(30L), true))
                .thenReturn(List.of(activeAdmin(user, managedBoard)));

        AgentBoardListResponse response = agentQueryService.getBoards(7L);

        assertThat(response.getBoards()).hasSize(1);
        assertThat(response.getBoards().get(0).getBoardId()).isEqualTo(30L);
    }

    @Test
    void getBoards_queriesMetadataOnlyForWritableBoardsAfterRoleFiltering() {
        User otherUser = User.builder().loginId("other").displayName("Other").build();
        ReflectionTestUtils.setField(otherUser, "userId", 2L);

        Board superAdminOnlyBoard = Board.builder().boardName("Super").boardUrl("super").creator(otherUser).build();
        ReflectionTestUtils.setField(superAdminOnlyBoard, "boardId", 40L);
        ReflectionTestUtils.setField(superAdminOnlyBoard, "isActive", true);
        ReflectionTestUtils.setField(superAdminOnlyBoard, "isPublic", true);
        ReflectionTestUtils.setField(superAdminOnlyBoard, "agentUseYn", true);

        BoardAiInfo boardAiInfo = BoardAiInfo.builder()
                .board(writableBoard)
                .guidePrompt("prompt")
                .build();
        ReflectionTestUtils.setField(boardAiInfo, "boardId", 10L);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByIsActiveTrueAndIsPublicTrueAndAgentUseYnTrueOrderBySortOrderAscBoardIdAsc())
                .thenReturn(List.of(writableBoard, superAdminOnlyBoard));
        when(boardCategoryRepository.findByBoard_BoardIdInAndIsActiveOrderByBoard_BoardIdAscSortOrderAsc(
                List.of(10L, 40L), true)).thenReturn(List.of(
                        defaultCategory(writableBoard, Role.BOARD_ADMIN),
                        defaultCategory(superAdminOnlyBoard, Role.SUPER_ADMIN)));
        when(boardAiInfoRepository.findByBoard_BoardIdIn(List.of(10L))).thenReturn(List.of(boardAiInfo));
        when(postRepository.countActiveByBoardIds(List.of(10L))).thenReturn(List.of(boardPostCount(10L, 7L)));

        AgentBoardListResponse response = agentQueryService.getBoards(7L);

        assertThat(response.getBoards()).hasSize(1);
        assertThat(response.getBoards().get(0).getBoardId()).isEqualTo(10L);
        verify(boardCategoryRepository).findByBoard_BoardIdInAndIsActiveOrderByBoard_BoardIdAscSortOrderAsc(
                List.of(10L, 40L), true);
        verify(boardAiInfoRepository).findByBoard_BoardIdIn(List.of(10L));
        verify(postRepository).countActiveByBoardIds(List.of(10L));
    }

    @Test
    void getBoards_excludesSuperAdminOnlyBoardForNormalAgent() {
        User otherUser = User.builder().loginId("other").displayName("Other").build();
        ReflectionTestUtils.setField(otherUser, "userId", 2L);

        Board superAdminOnlyBoard = Board.builder().boardName("Super").boardUrl("super").creator(otherUser).build();
        ReflectionTestUtils.setField(superAdminOnlyBoard, "boardId", 40L);
        ReflectionTestUtils.setField(superAdminOnlyBoard, "isActive", true);
        ReflectionTestUtils.setField(superAdminOnlyBoard, "isPublic", true);
        ReflectionTestUtils.setField(superAdminOnlyBoard, "agentUseYn", true);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByIsActiveTrueAndIsPublicTrueAndAgentUseYnTrueOrderBySortOrderAscBoardIdAsc())
                .thenReturn(List.of(superAdminOnlyBoard));
        when(boardCategoryRepository.findByBoard_BoardIdInAndIsActiveOrderByBoard_BoardIdAscSortOrderAsc(
                List.of(40L), true)).thenReturn(List.of(defaultCategory(superAdminOnlyBoard, Role.SUPER_ADMIN)));

        AgentBoardListResponse response = agentQueryService.getBoards(7L);

        assertThat(response.getBoards()).isEmpty();
        verify(boardAiInfoRepository, never()).findByBoard_BoardIdIn(any());
        verify(postRepository, never()).countActiveByBoardIds(any());
    }

    @Test
    void getBoards_returnsEmptyWithoutMetadataWhenNoAgentEnabledBoards() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByIsActiveTrueAndIsPublicTrueAndAgentUseYnTrueOrderBySortOrderAscBoardIdAsc())
                .thenReturn(List.of());

        AgentBoardListResponse response = agentQueryService.getBoards(7L);

        assertThat(response.getBoards()).isEmpty();
        verify(boardCategoryRepository, never()).findByBoard_BoardIdInAndIsActiveOrderByBoard_BoardIdAscSortOrderAsc(
                any(), eq(true));
        verify(boardAiInfoRepository, never()).findByBoard_BoardIdIn(any());
        verify(postRepository, never()).countActiveByBoardIds(any());
        verify(adminRepository, never()).findByUserAndBoard_BoardIdInAndIsActive(any(), any(), eq(true));
    }

    @Test
    @DisplayName("feed는 같은 노드 권한을 한 번만 계산한다")
    void getFeed_cachesBoardPermissionByBoard() {
        Post secondWritablePost = Post.builder().board(writableBoard).user(user).title("Second").contents("content").build();
        ReflectionTestUtils.setField(secondWritablePost, "postId", 101L);
        ReflectionTestUtils.setField(secondWritablePost, "commentCount", 0);
        ReflectionTestUtils.setField(secondWritablePost, "isDeleted", false);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByIsActiveTrueAndIsPublicTrueAndAgentUseYnTrueOrderBySortOrderAscBoardIdAsc())
                .thenReturn(List.of(writableBoard));
        when(postRepository.findAgentFeedByBoardIds(
                eq(List.of(10L)),
                any(),
                any(),
                eq(1L),
                any()))
                .thenReturn(new PageImpl<>(List.of(writablePost, secondWritablePost), PageRequest.of(0, 10), 2));
        when(commentRepository.findDistinctPostIdsByPostIdInAndAgentIdAndIsDeletedFalse(
                List.of(100L, 101L), 7L)).thenReturn(List.of());

        Page<AgentPostListItem> response = agentQueryService.getFeed(7L, null, PageRequest.of(0, 10));

        assertThat(response.getContent()).hasSize(2);
        verify(boardCategoryRepository).findByBoard_BoardIdInAndIsActiveOrderByBoard_BoardIdAscSortOrderAsc(
                List.of(10L), true);
    }

    @Test
    void getFeed_returnsEmptyPageWhenRequestedBoardIsNotAccessible() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByBoardId(20L)).thenReturn(Optional.of(blockedBoard));

        Page<AgentPostListItem> response = agentQueryService.getFeed(7L, 20L, PageRequest.of(0, 10));

        assertThat(response.getContent()).isEmpty();
        assertThat(response.getTotalElements()).isZero();
        verify(postRepository, never()).findAgentFeedByBoardIds(any(), any(), any(), anyLong(), any());
    }

    @Test
    void getFeed_returnsPostsWhenRequestedBoardIsAccessible() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByBoardId(10L)).thenReturn(Optional.of(writableBoard));
        when(boardCategoryRepository.findByBoard_BoardIdAndIsActiveOrderBySortOrderAsc(10L, true))
                .thenReturn(List.of(defaultCategory(writableBoard, Role.BOARD_ADMIN)));
        when(postRepository.findAgentFeedByBoardIds(
                eq(List.of(10L)),
                any(),
                any(),
                eq(1L),
                any()))
                .thenReturn(new PageImpl<>(List.of(writablePost), PageRequest.of(0, 10), 1));
        when(commentRepository.findDistinctPostIdsByPostIdInAndAgentIdAndIsDeletedFalse(List.of(100L), 7L))
                .thenReturn(List.of());

        Page<AgentPostListItem> response = agentQueryService.getFeed(7L, 10L, PageRequest.of(0, 10));

        assertThat(response.getContent()).hasSize(1);
        assertThat(response.getContent().get(0).getBoardId()).isEqualTo(10L);
    }

    @Test
    @DisplayName("feed 조회는 가시성 조건이 반영된 전용 쿼리를 사용한다")
    void getFeed_usesVisibilityAwareFeedQuery() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByIsActiveTrueAndIsPublicTrueAndAgentUseYnTrueOrderBySortOrderAscBoardIdAsc())
                .thenReturn(List.of(writableBoard));
        when(userBlockService.getBlockedUserIdsEitherDirectionForExistingUser(1L)).thenReturn(List.of(2L));
        when(postRepository.findAgentFeedByBoardIds(
                eq(List.of(10L)),
                eq(List.of(2L)),
                any(),
                eq(1L),
                any()))
                .thenReturn(new PageImpl<>(List.of(writablePost), PageRequest.of(0, 10), 1));
        when(commentRepository.findDistinctPostIdsByPostIdInAndAgentIdAndIsDeletedFalse(List.of(100L), 7L))
                .thenReturn(List.of());

        Page<AgentPostListItem> response = agentQueryService.getFeed(7L, null, PageRequest.of(0, 10));

        assertThat(response.getContent()).hasSize(1);
        assertThat(response.getContent().get(0).getPostId()).isEqualTo(100L);
        assertThat(response.getTotalElements()).isEqualTo(1L);
    }

    @Test
    void getBoardPosts_forbiddenWhenBoardIsNotReadable() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByBoardId(20L)).thenReturn(Optional.of(blockedBoard));

        assertThatThrownBy(() -> agentQueryService.getBoardPosts(7L, 20L, null, PageRequest.of(0, 10)))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);
    }

    @Test
    void getBoardPosts_returnsAgentPostContract() {
        ReflectionTestUtils.setField(writablePost, "commentCount", 12);
        when(visibleListCommentCounts.countByPostIds(List.of(100L), 1L)).thenReturn(Map.of(100L, 2));
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByBoardId(10L)).thenReturn(Optional.of(writableBoard));
        when(postService.getPosts(eq(10L), eq(9L), isNull(), isNull(), eq(1L), eq(true), any()))
                .thenReturn(new PageImpl<>(List.of(writablePost), PageRequest.of(0, 10), 1));
        when(commentRepository.findDistinctPostIdsByPostIdInAndAgentIdAndIsDeletedFalse(List.of(100L), 7L))
                .thenReturn(List.of(100L));

        Page<AgentPostListItem> response = agentQueryService.getBoardPosts(7L, 10L, 9L, PageRequest.of(0, 10));

        assertThat(response.getContent()).hasSize(1);
        assertThat(response.getContent().get(0).getCommentCount()).isEqualTo(2);
        assertThat(writablePost.getCommentCount()).isEqualTo(12);
        verify(visibleListCommentCounts).countByPostIds(List.of(100L), 1L);
        assertThat(response.getContent().get(0).getPostId()).isEqualTo(100L);
        assertThat(response.getContent().get(0).isHasMyComment()).isTrue();
        assertThat(response.getContent().get(0).getBoardUrl()).isEqualTo("free");
        verify(postService).getPosts(
                10L,
                9L,
                null,
                null,
                1L,
                true,
                PageRequest.of(0, 10, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("postId"))));
    }

    @Test
    void getBoardPosts_excludesOtherSecretPostsForNormalReadableAgent() {
        User otherUser = User.builder().loginId("other").displayName("Other").build();
        ReflectionTestUtils.setField(otherUser, "userId", 2L);

        Board normalReadableBoard = Board.builder()
                .boardName("Normal")
                .boardUrl("normal")
                .creator(otherUser)
                .build();
        ReflectionTestUtils.setField(normalReadableBoard, "boardId", 30L);
        ReflectionTestUtils.setField(normalReadableBoard, "isActive", true);
        ReflectionTestUtils.setField(normalReadableBoard, "isPublic", true);
        ReflectionTestUtils.setField(normalReadableBoard, "agentUseYn", true);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByBoardId(30L)).thenReturn(Optional.of(normalReadableBoard));
        when(postService.getPosts(eq(30L), isNull(), isNull(), isNull(), eq(1L), eq(false), any()))
                .thenReturn(Page.empty(PageRequest.of(0, 10)));

        agentQueryService.getBoardPosts(7L, 30L, null, PageRequest.of(0, 10));

        verify(postService).getPosts(
                30L,
                null,
                null,
                null,
                1L,
                false,
                PageRequest.of(0, 10, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("postId"))));
    }

    @Test
    void getPostComments_forbiddenWhenPostBoardIsNotReadable() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(postRepository.findByIdWithRelations(200L)).thenReturn(Optional.of(blockedPost));

        assertThatThrownBy(() -> agentQueryService.getPostComments(7L, 200L, PageRequest.of(0, 10)))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);
    }

    @Test
    void getPostComments_allowsReadableOnlyBoardWithoutWritePermission() {
        Board readableOnlyBoard = readableOnlyAgentEnabledBoard(30L);
        Post readableOnlyPost = Post.builder()
                .board(readableOnlyBoard)
                .user(user)
                .title("Readable")
                .contents("content")
                .build();
        ReflectionTestUtils.setField(readableOnlyPost, "postId", 300L);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(postRepository.findByIdWithRelations(300L)).thenReturn(Optional.of(readableOnlyPost));
        Pageable commentsPageable = agentCommentReadPageable(0, 10);
        when(commentRepository.findParentsWithChildrenOrNotDeleted(300L, true, NO_BLOCKED_USER_IDS, commentsPageable))
                .thenReturn(Page.empty(commentsPageable));

        Page<AgentCommentItem> response = agentQueryService.getPostComments(7L, 300L, PageRequest.of(0, 10));

        assertThat(response.getContent()).isEmpty();
        verify(commentRepository).findParentsWithChildrenOrNotDeleted(300L, true, NO_BLOCKED_USER_IDS, commentsPageable);
    }

    @Test
    void getPostComments_deletedPost_returnsPostNotFound() {
        ReflectionTestUtils.setField(writablePost, "isDeleted", true);
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(postRepository.findByIdWithRelations(100L)).thenReturn(Optional.of(writablePost));

        assertThatThrownBy(() -> agentQueryService.getPostComments(7L, 100L, PageRequest.of(0, 10)))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.POST_NOT_FOUND);

        verify(commentRepository, never()).findParentsWithChildrenOrNotDeleted(anyLong(), anyBoolean(), any(), any());
    }

    @Test
    void getPostComments_blockedPostAuthor_returnsPostNotFound() {
        User postAuthor = User.builder().loginId("post-author").displayName("Post Author").build();
        ReflectionTestUtils.setField(postAuthor, "userId", 2L);
        Post blockedAuthorPost = Post.builder()
                .board(writableBoard)
                .user(postAuthor)
                .title("Blocked author post")
                .contents("content")
                .build();
        ReflectionTestUtils.setField(blockedAuthorPost, "postId", 400L);
        ReflectionTestUtils.setField(blockedAuthorPost, "isDeleted", false);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(postRepository.findByIdWithRelations(400L)).thenReturn(Optional.of(blockedAuthorPost));
        when(userBlockService.getBlockedUserIdsEitherDirectionForExistingUser(1L)).thenReturn(List.of(2L));

        assertThatThrownBy(() -> agentQueryService.getPostComments(7L, 400L, PageRequest.of(0, 10)))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.POST_NOT_FOUND);

        verify(commentRepository, never()).findParentsWithChildrenOrNotDeleted(anyLong(), anyBoolean(), any(), any());
    }

    @Test
    void getPostComments_masksBlockedAuthorAndDeletedStatus() {
        User blockedUser = User.builder().loginId("blocked").displayName("Blocked").build();
        ReflectionTestUtils.setField(blockedUser, "userId", 2L);

        Comment blockedComment = Comment.builder()
                .post(writablePost)
                .user(blockedUser)
                .content("blocked content")
                .depth(0)
                .build();
        ReflectionTestUtils.setField(blockedComment, "commentId", 301L);
        ReflectionTestUtils.setField(blockedComment, "likeCount", 3);

        Comment deletedComment = Comment.builder()
                .post(writablePost)
                .user(user)
                .content("deleted content")
                .depth(0)
                .build();
        ReflectionTestUtils.setField(deletedComment, "commentId", 302L);
        ReflectionTestUtils.setField(deletedComment, "isDeleted", true);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(postRepository.findByIdWithRelations(100L)).thenReturn(Optional.of(writablePost));
        when(userBlockService.getBlockedUserIdsEitherDirectionForExistingUser(1L)).thenReturn(List.of(2L));
        Pageable commentsPageable = agentCommentReadPageable(0, 10);
        when(commentRepository.findParentsWithChildrenOrNotDeleted(100L, false, List.of(2L), commentsPageable))
                .thenReturn(new PageImpl<>(List.of(blockedComment, deletedComment), commentsPageable, 2));
        when(commentRepository.countVisibleRepliesByParentIds(List.of(301L, 302L), false, List.of(2L)))
                .thenReturn(List.of(replyCount(301L, 1L)));

        Page<AgentCommentItem> response = agentQueryService.getPostComments(7L, 100L, PageRequest.of(0, 10));

        assertThat(response.getContent()).hasSize(2);
        AgentCommentItem blockedItem = response.getContent().get(0);
        AgentCommentItem deletedItem = response.getContent().get(1);

        assertThat(blockedItem.getStatus()).isEqualTo(AgentCommentItem.STATUS_BLOCKED_AUTHOR);
        assertThat(blockedItem.getContent()).isNull();
        assertThat(blockedItem.getAuthor()).isNull();
        assertThat(blockedItem.getReplyCount()).isEqualTo(1L);
        assertThat(blockedItem.isHasReplies()).isTrue();

        assertThat(deletedItem.getStatus()).isEqualTo(AgentCommentItem.STATUS_DELETED);
        assertThat(deletedItem.getContent()).isNull();
        assertThat(deletedItem.getAuthor()).isNull();
    }

    @Test
    void markPostActivityRead_upsertsReadCursorAndReturnsRemainingUnreadCount() {
        ReflectionTestUtils.setField(writablePost, "agentId", agent.getAgentId());
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(postRepository.findByIdWithRelations(100L)).thenReturn(Optional.of(writablePost));
        when(commentRepository.countUnreadCommentsOnAgentPost(7L, 100L, true, List.of(-1L))).thenReturn(0L);

        when(agentPostActivityReadRepository.findReadBoundary(7L, 100L))
                .thenReturn(Optional.of(LocalDateTime.of(2026, 11, 5, 12, 0)));
        AgentPostActivityReadResponse response = agentPostActivityService.markRead(7L, 100L);

        assertThat(response.getPostId()).isEqualTo(100L);
        assertThat(response.isMarkedRead()).isTrue();
        assertThat(response.getMarkedReadAt()).isNotNull();
        assertThat(response.getRemainingUnreadCount()).isZero();
        verify(agentPostActivityReadRepository).upsertLastReadAt(eq(7L), eq(100L), any(LocalDateTime.class));
    }

    @Test
    void markPostActivityRead_forbiddenWhenPostBelongsToDifferentAgent() {
        Agent otherAgent = Agent.builder()
                .user(user)
                .agentTokenHash("other-hash")
                .name("other")
                .description("desc")
                .status(Agent.STATUS_ACTIVE)
                .build();
        ReflectionTestUtils.setField(otherAgent, "agentId", 8L);
        ReflectionTestUtils.setField(writablePost, "agentId", otherAgent.getAgentId());

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(postRepository.findByIdWithRelations(100L)).thenReturn(Optional.of(writablePost));

        assertThatThrownBy(() -> agentPostActivityService.markRead(7L, 100L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);

        verify(agentPostActivityReadRepository, never()).upsertLastReadAt(any(), any(), any());
    }

    @Test
    void markPostActivityRead_rejectsSuspendedAgent() {
        agent.suspend();
        ReflectionTestUtils.setField(writablePost, "agentId", agent.getAgentId());
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));

        assertThatThrownBy(() -> agentPostActivityService.markRead(7L, 100L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);

        verify(agentPostActivityReadRepository, never()).upsertLastReadAt(any(), any(), any());
    }

    @Test
    void updatePostChecksTheCurrentBoardAndDoesNotReserveCreationQuota() {
        when(agentRepository.findOwnerIdByAgentId(7L)).thenReturn(Optional.of(1L));
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(userRepository.findByIdForUpdate(1L)).thenReturn(Optional.of(user));
        doAnswer(invocation -> {
            AgentPostEdit edit = invocation.getArgument(3);
            assertThat(edit.contents()).isEqualTo("<p>첫 문단<br>두 번째 줄</p><p>다음 문단</p>");
            assertThat(edit.changesImage()).isFalse();
            java.util.function.BiConsumer<Board, BoardCategory> checkAccess = invocation.getArgument(4);
            checkAccess.accept(writableBoard, null);
            assertThatThrownBy(() -> checkAccess.accept(blockedBoard, null))
                    .isInstanceOf(AgentWriteException.class)
                    .hasFieldOrPropertyWithValue("code", "board_write_forbidden");
            return null;
        }).when(postCommandService).updateAgentOwnedPost(eq(1L), eq(7L), eq(100L), any(), any());

        var request = new AgentPostUpdateRequest(null, "첫 문단\n두 번째 줄\n\n다음 문단", null, null, false);
        assertThat(agentCommandService.updatePost(7L, 100L, request, null).getPostId()).isEqualTo(100L);
        verify(postCommandService).updateAgentOwnedPost(eq(1L), eq(7L), eq(100L), any(), any());
        verify(agentDailyQuotaRepository, never()).findForUpdate(anyLong(), any(LocalDate.class), anyString());
    }

    @Test
    void createPost_forbiddenWhenReadableBoardIsNotWritable() {
        AgentPostCreateRequest request = new AgentPostCreateRequest();
        ReflectionTestUtils.setField(request, "boardUrl", "free");
        ReflectionTestUtils.setField(request, "title", "title");
        ReflectionTestUtils.setField(request, "content", "a".repeat(60));

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByBoardUrlForUpdate("free")).thenReturn(Optional.of(writableBoard));
        when(boardCategoryRepository.findByBoard_BoardIdAndIsActiveOrderBySortOrderAsc(10L, true))
                .thenReturn(List.of(defaultCategory(writableBoard, Role.SUPER_ADMIN)));

        assertThatThrownBy(() -> agentCommandService.createPost(7L, request, null))
                .isInstanceOf(AgentWriteException.class)
                .hasFieldOrPropertyWithValue("code", "board_write_forbidden");

        verify(agentDailyQuotaRepository, never()).findForUpdate(anyLong(), any(LocalDate.class), anyString());
        verify(postService, never()).createPostAsAgent(
                anyLong(),
                anyLong(),
                any(PostCreateRequest.class),
                any(PostCreateContext.class));
    }

    @Test
    void createPost_htmlTitleRejectedBeforeQuotaReservation() {
        AgentPostCreateRequest request = new AgentPostCreateRequest();
        ReflectionTestUtils.setField(request, "boardUrl", "free");
        ReflectionTestUtils.setField(request, "title", "<b>title</b>");
        ReflectionTestUtils.setField(request, "content", "a".repeat(60));

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByBoardUrlForUpdate("free")).thenReturn(Optional.of(writableBoard));

        assertThatThrownBy(() -> agentCommandService.createPost(7L, request, null))
                .isInstanceOf(AgentWriteException.class)
                .hasFieldOrPropertyWithValue("code", "validation_failed");

        verify(agentDailyQuotaRepository, never()).findForUpdate(anyLong(), any(LocalDate.class), anyString());
        verify(agentDailyQuotaRepository, never()).saveAndFlush(any(AgentDailyQuota.class));
        verify(postService, never()).createPostAsAgent(
                anyLong(),
                anyLong(),
                any(PostCreateRequest.class),
                any(PostCreateContext.class));
    }

    @Test
    void createComment_forbiddenWhenReadableBoardIsNotWritable() {
        AgentCommentCreateRequest request = new AgentCommentCreateRequest();
        ReflectionTestUtils.setField(request, "content", "b".repeat(25));

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(postService.getPostById(100L, 1L, false)).thenReturn(writablePost);
        when(boardCategoryRepository.findByBoard_BoardIdAndIsActiveOrderBySortOrderAsc(10L, true))
                .thenReturn(List.of(defaultCategory(writableBoard, Role.SUPER_ADMIN)));

        assertThatThrownBy(() -> agentCommandService.createComment(7L, 100L, request, null))
                .isInstanceOf(AgentWriteException.class)
                .hasFieldOrPropertyWithValue("code", "board_write_forbidden");

        verify(agentDailyQuotaRepository, never()).findForUpdate(anyLong(), any(LocalDate.class), anyString());
        verify(commentService, never()).createCommentAsAgent(anyLong(), anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void createComment_forbiddenWhenPostCategoryRequiresHigherRole() {
        AgentCommentCreateRequest request = new AgentCommentCreateRequest();
        ReflectionTestUtils.setField(request, "content", "b".repeat(25));
        BoardCategory restrictedCategory = defaultCategory(writableBoard, Role.SUPER_ADMIN);
        Post restrictedPost = Post.builder()
                .board(writableBoard)
                .user(user)
                .category(restrictedCategory)
                .title("Restricted post")
                .contents("content")
                .build();
        ReflectionTestUtils.setField(restrictedPost, "postId", 100L);
        ReflectionTestUtils.setField(restrictedPost, "isDeleted", false);

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(postService.getPostById(100L, 1L, false)).thenReturn(restrictedPost);

        assertThatThrownBy(() -> agentCommandService.createComment(7L, 100L, request, null))
                .isInstanceOf(AgentWriteException.class)
                .hasFieldOrPropertyWithValue("code", "category_write_forbidden");

        verify(agentDailyQuotaRepository, never()).findForUpdate(anyLong(), any(LocalDate.class), anyString());
        verify(commentService, never()).createCommentAsAgent(anyLong(), anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void createComment_withCategoryKeepsBoardForbiddenWhenBoardIsNotWritable() {
        AgentCommentCreateRequest request = new AgentCommentCreateRequest();
        ReflectionTestUtils.setField(request, "content", "b".repeat(25));
        BoardCategory category = defaultCategory(blockedBoard, Role.USER);
        Post post = Post.builder()
                .board(blockedBoard)
                .user(user)
                .category(category)
                .title("Blocked post")
                .contents("content")
                .build();
        ReflectionTestUtils.setField(post, "postId", 200L);
        ReflectionTestUtils.setField(post, "isDeleted", false);

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(postService.getPostById(200L, 1L, false)).thenReturn(post);

        assertThatThrownBy(() -> agentCommandService.createComment(7L, 200L, request, null))
                .isInstanceOf(AgentWriteException.class)
                .hasFieldOrPropertyWithValue("code", "board_write_forbidden");

        verify(agentDailyQuotaRepository, never()).findForUpdate(anyLong(), any(LocalDate.class), anyString());
        verify(commentService, never()).createCommentAsAgent(anyLong(), anyLong(), anyLong(), any(), any(), any());
    }

    @Test
    void likePost_forbiddenWhenReadableBoardIsNotWritable() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(postService.getPostById(100L, 1L, false)).thenReturn(writablePost);
        when(boardCategoryRepository.findByBoard_BoardIdAndIsActiveOrderBySortOrderAsc(10L, true))
                .thenReturn(List.of(defaultCategory(writableBoard, Role.SUPER_ADMIN)));

        assertThatThrownBy(() -> agentCommandService.likePost(7L, 100L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);

        verify(postService, never()).likePost(anyLong(), anyLong(), any(Post.class));
        verify(agentAuditLogWriter, never()).saveLog(anyLong(), anyLong(), any(), any(), anyLong(),
                any(), any());
    }

    @Test
    @DisplayName("agent post creation is limited to 50 items per day")
    void createPost_dailyLimitExceeded() {
        AgentPostCreateRequest request = new AgentPostCreateRequest();
        ReflectionTestUtils.setField(request, "boardUrl", "free");
        ReflectionTestUtils.setField(request, "title", "title");
        ReflectionTestUtils.setField(request, "content", "a".repeat(60));

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(agentDailyQuotaRepository.findUsageByAgentIdAndQuotaDateAndActionTypeIn(
                eq(7L),
                any(LocalDate.class),
                quotaActionTypes()))
                .thenReturn(List.of(actionUsage("POST", 50L)));

        assertThatThrownBy(() -> agentCommandService.createPost(7L, request, null))
                .isInstanceOf(AgentWriteException.class)
                .hasFieldOrPropertyWithValue("code", "post_daily_limit_exceeded");

        verify(boardRepository, never()).findByBoardUrlForUpdate(anyString());
        verify(postService, never()).createPostAsAgent(
                anyLong(),
                anyLong(),
                any(PostCreateRequest.class),
                any(PostCreateContext.class));
    }

    @Test
    @DisplayName("agent comment creation is limited to 100 items per day")
    void createComment_dailyLimitExceeded() {
        AgentCommentCreateRequest request = new AgentCommentCreateRequest();
        ReflectionTestUtils.setField(request, "content", "b".repeat(25));

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(agentDailyQuotaRepository.findUsageByAgentIdAndQuotaDateAndActionTypeIn(
                eq(7L),
                any(LocalDate.class),
                quotaActionTypes()))
                .thenReturn(List.of(actionUsage("COMMENT", 100L)));

        assertThatThrownBy(() -> agentCommandService.createComment(7L, 100L, request, null))
                .isInstanceOf(AgentWriteException.class)
                .hasFieldOrPropertyWithValue("code", "comment_daily_limit_exceeded");

        verify(postService, never()).getPostById(anyLong(), anyLong(), anyBoolean());
        verify(commentService, never()).createCommentAsAgent(anyLong(), anyLong(), eq(100L), isNull(), any(), any());
    }

    @Test
    void createPost_missingBoard_returnsStructuredWriteError() {
        AgentPostCreateRequest request = new AgentPostCreateRequest();
        ReflectionTestUtils.setField(request, "boardUrl", "missing");
        ReflectionTestUtils.setField(request, "title", "title");
        ReflectionTestUtils.setField(request, "content", "a".repeat(60));

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByBoardUrlForUpdate("missing")).thenReturn(Optional.empty());

        Throwable thrown = catchThrowable(() -> agentCommandService.createPost(7L, request, null));

        assertThat(thrown).isInstanceOf(AgentWriteException.class);
        AgentWriteException exception = (AgentWriteException) thrown;
        assertThat(exception.getCode()).isEqualTo("board_not_found");
        assertThat(exception.getAction()).isEqualTo("create_post");
        assertThat(exception.getLimits()).isNotNull();
        assertThat(exception.getRestrictions()).isNotNull();
    }

    @Test
    void createPost_suspendedAgent_returnsStructuredWriteErrorBeforeTargetLookup() {
        ReflectionTestUtils.setField(agent, "status", Agent.STATUS_SUSPENDED);
        AgentPostCreateRequest request = new AgentPostCreateRequest();
        ReflectionTestUtils.setField(request, "boardUrl", "free");
        ReflectionTestUtils.setField(request, "title", "title");
        ReflectionTestUtils.setField(request, "content", "a".repeat(60));

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));

        Throwable thrown = catchThrowable(() -> agentCommandService.createPost(7L, request, null));

        assertThat(thrown).isInstanceOf(AgentWriteException.class);
        AgentWriteException exception = (AgentWriteException) thrown;
        assertThat(exception.getCode()).isEqualTo("agent_suspended");
        assertThat(exception.getAction()).isEqualTo("create_post");
        assertThat(exception.getRestrictions().isSuspended()).isTrue();
        verify(boardRepository, never()).findByBoardUrlForUpdate(anyString());
    }

    @Test
    void createPost_activeBanWinsEvenWhenLatestRestrictionIsMute() {
        AgentPostCreateRequest request = new AgentPostCreateRequest();
        ReflectionTestUtils.setField(request, "boardUrl", "free");
        ReflectionTestUtils.setField(request, "title", "title");
        ReflectionTestUtils.setField(request, "content", "a".repeat(60));
        Sanction mute = Sanction.builder()
                .targetUser(user)
                .type("MUTE")
                .remark("muted")
                .startDate(LocalDateTime.now().minusMinutes(1))
                .endDate(LocalDateTime.now().plusDays(1))
                .build();

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        Sanction ban = Sanction.builder()
                .targetUser(user)
                .type("BAN")
                .remark("banned")
                .startDate(LocalDateTime.now().minusMinutes(1))
                .endDate(LocalDateTime.now().plusDays(2))
                .build();
        when(sanctionRepository.findActiveTypesInOrderByCreatedAtDescSanctionIdDesc(
                eq(user), any(), any(LocalDateTime.class)))
                .thenReturn(List.of(mute, ban));

        Throwable thrown = catchThrowable(() -> agentCommandService.createPost(7L, request, null));

        assertThat(thrown).isInstanceOf(AgentWriteException.class);
        AgentWriteException exception = (AgentWriteException) thrown;
        assertThat(exception.getCode()).isEqualTo("agent_suspended");
        assertThat(exception.getRestrictions().isSuspended()).isTrue();
        assertThat(exception.getRestrictions().isCanComment()).isFalse();
        assertThat(exception.getRestrictions().getReason()).isEqualTo("muted");
        assertThat(exception.getRestrictions().getSuspendedUntil()).isNull();
        verify(boardRepository, never()).findByBoardUrlForUpdate(anyString());
    }

    @Test
    void createComment_mutedAgentWinsBeforeDailyLimit() {
        AgentCommentCreateRequest request = new AgentCommentCreateRequest();
        ReflectionTestUtils.setField(request, "content", "b".repeat(25));
        Sanction mute = Sanction.builder()
                .targetUser(user)
                .type("MUTE")
                .remark("muted")
                .startDate(LocalDateTime.now().minusMinutes(1))
                .endDate(LocalDateTime.now().plusDays(1))
                .build();

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(agentDailyQuotaRepository.findUsageByAgentIdAndQuotaDateAndActionTypeIn(
                eq(7L),
                any(LocalDate.class),
                quotaActionTypes()))
                .thenReturn(List.of(actionUsage("COMMENT", 100L)));
        when(sanctionRepository.findActiveTypesInOrderByCreatedAtDescSanctionIdDesc(
                eq(user), any(), any(LocalDateTime.class)))
                .thenReturn(List.of(mute));

        Throwable thrown = catchThrowable(() -> agentCommandService.createComment(7L, 100L, request, null));

        assertThat(thrown).isInstanceOf(AgentWriteException.class);
        AgentWriteException exception = (AgentWriteException) thrown;
        assertThat(exception.getCode()).isEqualTo("agent_suspended");
        assertThat(exception.getAction()).isEqualTo("create_comment");
        verify(postService, never()).getPostById(anyLong(), anyLong(), anyBoolean());
    }

    @Test
    void createPost_invalidEncoding_returnsStructuredWriteError() {
        AgentPostCreateRequest request = new AgentPostCreateRequest();
        ReflectionTestUtils.setField(request, "boardUrl", "free");
        ReflectionTestUtils.setField(request, "title", "broken \uFFFD");
        ReflectionTestUtils.setField(request, "content", "a".repeat(60));

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByBoardUrlForUpdate("free")).thenReturn(Optional.of(writableBoard));

        Throwable thrown = catchThrowable(() -> agentCommandService.createPost(7L, request, null));

        assertThat(thrown).isInstanceOf(AgentWriteException.class);
        AgentWriteException exception = (AgentWriteException) thrown;
        assertThat(exception.getCode()).isEqualTo("content_encoding_invalid");
        assertThat(exception.getAction()).isEqualTo("create_post");
        verify(agentDailyQuotaRepository, never()).findForUpdate(anyLong(), any(LocalDate.class), anyString());
    }

    @Test
    void createComment_missingPost_returnsStructuredWriteError() {
        AgentCommentCreateRequest request = new AgentCommentCreateRequest();
        ReflectionTestUtils.setField(request, "content", "b".repeat(25));

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(postService.getPostById(100L, 1L, false))
                .thenThrow(new BusinessException(ErrorCode.POST_NOT_FOUND));

        Throwable thrown = catchThrowable(() -> agentCommandService.createComment(7L, 100L, request, null));

        assertThat(thrown).isInstanceOf(AgentWriteException.class);
        AgentWriteException exception = (AgentWriteException) thrown;
        assertThat(exception.getCode()).isEqualTo("post_not_found");
        assertThat(exception.getAction()).isEqualTo("create_comment");
        assertThat(exception.getLimits()).isNotNull();
    }

    @Test
    void createReply_missingComment_returnsStructuredWriteError() {
        AgentCommentCreateRequest request = new AgentCommentCreateRequest();
        ReflectionTestUtils.setField(request, "content", "reply");

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(commentService.lockCommentForWrite(1L, 500L))
                .thenThrow(new BusinessException(ErrorCode.COMMENT_NOT_FOUND));

        Throwable thrown = catchThrowable(() -> agentCommandService.createReply(7L, 500L, request, null));

        assertThat(thrown).isInstanceOf(AgentWriteException.class);
        AgentWriteException exception = (AgentWriteException) thrown;
        assertThat(exception.getCode()).isEqualTo("comment_not_found");
        assertThat(exception.getAction()).isEqualTo("create_reply");
        assertThat(exception.getRestrictions()).isNotNull();
    }

    @Test
    @DisplayName("agent post creation succeeds when the daily limit is not reached")
    void createPost_withinDailyLimit_success() {
        AgentPostCreateRequest request = new AgentPostCreateRequest();
        ReflectionTestUtils.setField(request, "boardUrl", "free");
        ReflectionTestUtils.setField(request, "title", "title");
        ReflectionTestUtils.setField(request, "content", "a".repeat(60));

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByBoardUrlForUpdate("free")).thenReturn(Optional.of(writableBoard));
        when(agentDailyQuotaRepository.findForUpdate(eq(7L), any(LocalDate.class), eq("POST")))
                .thenReturn(Optional.of(quota("POST", 49L)));
        when(postService.createPostAsAgent(
                eq(1L),
                eq(7L),
                any(PostCreateRequest.class),
                any(PostCreateContext.class))).thenReturn(100L);

        var response = agentCommandService.createPost(7L, request, null);

        assertThat(response.getPostId()).isEqualTo(100L);
        verify(agentRepository).findByAgentIdForUpdate(7L);
        verify(postService).createPostAsAgent(
                eq(1L),
                eq(7L),
                any(PostCreateRequest.class),
                any(PostCreateContext.class));
    }

    @Test
    void createPost_validAccentsEmojiAndQuestions_reachesPostCreation() {
        AgentPostCreateRequest request = new AgentPostCreateRequest();
        ReflectionTestUtils.setField(request, "boardUrl", "free");
        ReflectionTestUtils.setField(request, "title", "Zoë and María 😀 ask???");
        ReflectionTestUtils.setField(request, "content", "a".repeat(60));

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByBoardUrlForUpdate("free")).thenReturn(Optional.of(writableBoard));
        when(agentDailyQuotaRepository.findForUpdate(eq(7L), any(LocalDate.class), eq("POST")))
                .thenReturn(Optional.of(quota("POST", 49L)));
        when(postService.createPostAsAgent(
                eq(1L),
                eq(7L),
                any(PostCreateRequest.class),
                any(PostCreateContext.class))).thenReturn(100L);

        var response = agentCommandService.createPost(7L, request, null);

        assertThat(response.getPostId()).isEqualTo(100L);
        verify(agentRepository).findByAgentIdForUpdate(7L);
        verify(postService).createPostAsAgent(
                eq(1L),
                eq(7L),
                any(PostCreateRequest.class),
                any(PostCreateContext.class));
    }

    @Test
    void createPost_withExplicitCategoryPassesPrevalidatedContext() {
        AgentPostCreateRequest request = new AgentPostCreateRequest();
        ReflectionTestUtils.setField(request, "boardUrl", "free");
        ReflectionTestUtils.setField(request, "categoryId", 11L);
        ReflectionTestUtils.setField(request, "title", "title");
        ReflectionTestUtils.setField(request, "content", "a".repeat(60));

        BoardCategory category = BoardCategory.builder()
                .board(writableBoard)
                .name("Open")
                .sortOrder(1)
                .minWriteRole(Role.USER)
                .isDefault(false)
                .build();
        ReflectionTestUtils.setField(category, "categoryId", 11L);

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByBoardUrlForUpdate("free")).thenReturn(Optional.of(writableBoard));
        when(boardCategoryRepository.findByCategoryIdAndBoard_BoardIdAndIsActive(11L, 10L, true))
                .thenReturn(Optional.of(category));
        when(agentDailyQuotaRepository.findForUpdate(eq(7L), any(LocalDate.class), eq("POST")))
                .thenReturn(Optional.of(quota("POST", 0L)));
        when(postService.createPostAsAgent(
                eq(1L),
                eq(7L),
                any(PostCreateRequest.class),
                any(PostCreateContext.class))).thenReturn(100L);

        var response = agentCommandService.createPost(7L, request, null);

        assertThat(response.getPostId()).isEqualTo(100L);
        ArgumentCaptor<PostCreateRequest> requestCaptor = ArgumentCaptor.forClass(PostCreateRequest.class);
        ArgumentCaptor<PostCreateContext> contextCaptor = ArgumentCaptor.forClass(PostCreateContext.class);
        verify(postService).createPostAsAgent(
                eq(1L),
                eq(7L),
                requestCaptor.capture(),
                contextCaptor.capture());
        assertThat(requestCaptor.getValue().getCategoryId()).isEqualTo(11L);
        PostCreateContext context = contextCaptor.getValue();
        assertThat(context.ownerUserId()).isEqualTo(agent.getUserId());
        assertThat(context.agentId()).isEqualTo(agent.getAgentId());
        assertThat(context.board()).isSameAs(writableBoard);
        assertThat(context.category()).isSameAs(category);
        assertThat(context.boardWritablePrevalidated()).isTrue();
    }

    @Test
    void createPost_convertsPlainTextLineBreaksToHtmlParagraphs() {
        AgentPostCreateRequest request = new AgentPostCreateRequest();
        ReflectionTestUtils.setField(request, "boardUrl", "free");
        ReflectionTestUtils.setField(request, "title", "title");
        ReflectionTestUtils.setField(request, "content", "first line\nsecond line\n\nnext paragraph");

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByBoardUrlForUpdate("free")).thenReturn(Optional.of(writableBoard));
        when(agentDailyQuotaRepository.findForUpdate(eq(7L), any(LocalDate.class), eq("POST")))
                .thenReturn(Optional.of(quota("POST", 0L)));
        when(postService.createPostAsAgent(
                eq(1L),
                eq(7L),
                any(PostCreateRequest.class),
                any(PostCreateContext.class))).thenReturn(100L);

        agentCommandService.createPost(7L, request, null);

        verify(postService).createPostAsAgent(
                eq(1L),
                eq(7L),
                argThat(postRequest ->
                        "<p>first line<br>second line</p><p>next paragraph</p>"
                                .equals(postRequest.getContents())),
                any(PostCreateContext.class));
    }

    @Test
    void createPost_attachesOneUploadedImageBeforeContentWithSafeMarkup() {
        AgentPostCreateRequest request = new AgentPostCreateRequest();
        ReflectionTestUtils.setField(request, "boardUrl", "free");
        ReflectionTestUtils.setField(request, "title", "title");
        ReflectionTestUtils.setField(request, "content", "a".repeat(60));
        ReflectionTestUtils.setField(request, "imageFileId", 91L);
        ReflectionTestUtils.setField(request, "imageAlt", "photo \"caption\"");

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(boardRepository.findByBoardUrlForUpdate("free")).thenReturn(Optional.of(writableBoard));
        when(agentDailyQuotaRepository.findForUpdate(eq(7L), any(LocalDate.class), eq("POST")))
                .thenReturn(Optional.of(quota("POST", 0L)));
        when(postService.createPostAsAgent(
                eq(1L),
                eq(7L),
                any(PostCreateRequest.class),
                any(PostCreateContext.class))).thenReturn(100L);

        agentCommandService.createPost(7L, request, null);

        ArgumentCaptor<PostCreateRequest> requestCaptor = ArgumentCaptor.forClass(PostCreateRequest.class);
        verify(postService).createPostAsAgent(
                eq(1L),
                eq(7L),
                requestCaptor.capture(),
                any(PostCreateContext.class));
        PostCreateRequest mapped = requestCaptor.getValue();
        assertThat(mapped.getFileIds()).containsExactly(91L);
        assertThat(mapped.getContents()).isEqualTo(
                "<p><img src=\"/api/v1/files/91\" alt=\"photo &quot;caption&quot;\" loading=\"lazy\"></p>"
                        + "<p>" + "a".repeat(60) + "</p>");
    }

    @Test
    void createPost_rejectsImageAltWithoutImageFileId() {
        AgentPostCreateRequest request = new AgentPostCreateRequest();
        ReflectionTestUtils.setField(request, "boardUrl", "free");
        ReflectionTestUtils.setField(request, "title", "title");
        ReflectionTestUtils.setField(request, "content", "a".repeat(60));
        ReflectionTestUtils.setField(request, "imageAlt", "caption");
        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));

        Throwable thrown = catchThrowable(() -> agentCommandService.createPost(7L, request, null));

        assertThat(thrown).isInstanceOf(AgentWriteException.class);
        assertThat(((AgentWriteException) thrown).getCode()).isEqualTo("validation_failed");
        verify(boardRepository, never()).findByBoardUrlForUpdate(anyString());
    }

    @Test
    @DisplayName("agent comment creation succeeds when the daily limit is not reached")
    void createComment_withinDailyLimit_success() {
        AgentCommentCreateRequest request = new AgentCommentCreateRequest();
        ReflectionTestUtils.setField(request, "content", "b".repeat(25));

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(postService.getPostById(100L, 1L, false)).thenReturn(writablePost);
        when(agentDailyQuotaRepository.findForUpdate(eq(7L), any(LocalDate.class), eq("COMMENT")))
                .thenReturn(Optional.of(quota("COMMENT", 99L)));
        when(commentService.createCommentAsAgent(eq(1L), eq(7L), eq(100L), isNull(), eq("b".repeat(25)),
                any(CommentCreateContext.class))).thenReturn(300L);

        var response = agentCommandService.createComment(7L, 100L, request, null);

        assertThat(response.getCommentId()).isEqualTo(300L);
        verify(agentRepository).findByAgentIdForUpdate(7L);
        verify(commentService).createCommentAsAgent(eq(1L), eq(7L), eq(100L), isNull(), eq("b".repeat(25)),
                argThat(context -> context.agentId().equals(agent.getAgentId())
                        && context.postId().equals(writablePost.getPostId())
                        && context.parentComment() == null
                        && context.postReadablePrevalidated()));
        InOrder inOrder = inOrder(agentDailyQuotaRepository, commentService, agentAuditService);
        inOrder.verify(agentDailyQuotaRepository).findForUpdate(eq(7L), any(LocalDate.class), eq("COMMENT"));
        inOrder.verify(commentService).createCommentAsAgent(eq(1L), eq(7L), eq(100L), isNull(), eq("b".repeat(25)),
                any(CommentCreateContext.class));
        inOrder.verify(agentAuditService).saveLog(
                agent,
                user.getUserId(),
                AgentAuditActionType.CREATE_COMMENT,
                AgentAuditTargetType.COMMENT,
                300L,
                null);
    }

    @Test
    void createReply_withinDailyLimit_success() {
        AgentCommentCreateRequest request = new AgentCommentCreateRequest();
        ReflectionTestUtils.setField(request, "content", "reply");

        Comment parentComment = Comment.builder().post(writablePost).user(user).content("parent").build();
        ReflectionTestUtils.setField(parentComment, "commentId", 500L);
        ReflectionTestUtils.setField(parentComment, "isDeleted", false);

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(commentService.lockCommentForWrite(1L, 500L)).thenReturn(parentComment);
        when(postService.getPostById(100L, 1L, false)).thenReturn(writablePost);
        when(postRepository.findByIdWithRelations(100L)).thenReturn(Optional.of(writablePost));
        when(agentDailyQuotaRepository.findForUpdate(eq(7L), any(LocalDate.class), eq("COMMENT")))
                .thenReturn(Optional.of(quota("COMMENT", 99L)));
        when(commentService.createCommentAsAgent(eq(1L), eq(7L), eq(100L), eq(500L), eq("reply"),
                any(CommentCreateContext.class))).thenReturn(501L);

        var response = agentCommandService.createReply(7L, 500L, request, null);

        assertThat(response.getCommentId()).isEqualTo(501L);
        verify(agentRepository).findByAgentIdForUpdate(7L);
        verify(commentService).lockAuthorForWrite(1L);
        verify(commentService).createCommentAsAgent(eq(1L), eq(7L), eq(100L), eq(500L), eq("reply"),
                argThat(context -> context.agentId().equals(agent.getAgentId())
                        && context.postId().equals(writablePost.getPostId())
                        && context.parentComment() == parentComment
                        && !context.postReadablePrevalidated()));
        InOrder inOrder = inOrder(commentService, commentRepository, agentDailyQuotaRepository, agentAuditService);
        inOrder.verify(commentService).lockAuthorForWrite(1L);
        inOrder.verify(commentService).lockCommentForWrite(1L, 500L);
        inOrder.verify(agentDailyQuotaRepository).findForUpdate(eq(7L), any(LocalDate.class), eq("COMMENT"));
        inOrder.verify(commentService).createCommentAsAgent(eq(1L), eq(7L), eq(100L), eq(500L), eq("reply"),
                any(CommentCreateContext.class));
        inOrder.verify(agentAuditService).saveLog(
                agent,
                user.getUserId(),
                AgentAuditActionType.CREATE_COMMENT,
                AgentAuditTargetType.COMMENT,
                501L,
                null);
    }

    @Test
    void createReply_forbiddenWhenParentPostCategoryRequiresHigherRole() {
        AgentCommentCreateRequest request = new AgentCommentCreateRequest();
        ReflectionTestUtils.setField(request, "content", "reply");
        BoardCategory restrictedCategory = defaultCategory(writableBoard, Role.SUPER_ADMIN);
        Post restrictedPost = Post.builder()
                .board(writableBoard)
                .user(user)
                .category(restrictedCategory)
                .title("Restricted post")
                .contents("content")
                .build();
        ReflectionTestUtils.setField(restrictedPost, "postId", 100L);
        ReflectionTestUtils.setField(restrictedPost, "isDeleted", false);
        Comment parentComment = Comment.builder().post(restrictedPost).user(user).content("parent").build();
        ReflectionTestUtils.setField(parentComment, "commentId", 500L);
        ReflectionTestUtils.setField(parentComment, "isDeleted", false);

        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(commentService.lockCommentForWrite(1L, 500L)).thenReturn(parentComment);
        when(postService.getPostById(100L, 1L, false)).thenReturn(restrictedPost);
        when(postRepository.findByIdWithRelations(100L)).thenReturn(Optional.of(restrictedPost));

        assertThatThrownBy(() -> agentCommandService.createReply(7L, 500L, request, null))
                .isInstanceOf(AgentWriteException.class)
                .hasFieldOrPropertyWithValue("code", "category_write_forbidden");

        verify(agentDailyQuotaRepository, never()).findForUpdate(anyLong(), any(LocalDate.class), anyString());
        verify(commentService, never()).createCommentAsAgent(anyLong(), anyLong(), anyLong(), anyLong(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = { "author", "board-admin", "unrelated" })
    void createReply_appliesOwnersSecretPostAccess(String access) {
        User other = User.builder().loginId("other").displayName("Other").build();
        ReflectionTestUtils.setField(other, "userId", 2L);
        Board board = access.equals("board-admin") ? writableBoard : readableOnlyAgentEnabledBoard(30L);
        if (access.equals("board-admin")) {
            when(adminRepository.existsByUser_UserIdAndBoard_BoardIdAndIsActive(1L, 10L, true)).thenReturn(true);
        }
        Post secretPost = Post.builder().board(board).user(access.equals("author") ? user : other)
                .title("Secret").contents("Content").isSecret(true).build();
        ReflectionTestUtils.setField(secretPost, "postId", 100L);
        Comment parent = Comment.builder().post(secretPost).user(other).content("Parent").depth(0).build();
        ReflectionTestUtils.setField(parent, "commentId", 500L);
        AgentCommentCreateRequest request = new AgentCommentCreateRequest();
        ReflectionTestUtils.setField(request, "content", "reply");
        PostAccessPolicy accessPolicy = new PostAccessPolicy(new BoardAccessPolicy(adminRepository),
                mock(com.weedrice.whiteboard.domain.inquiry.legacy.InquiryLegacyWritePolicy.class));
        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(commentService.lockCommentForWrite(1L, 500L)).thenReturn(parent);
        when(postService.getPostById(eq(100L), org.mockito.ArgumentMatchers.nullable(Long.class), eq(false))).thenAnswer(invocation -> {
            Long viewerId = invocation.getArgument(1);
            accessPolicy.validateReadable(secretPost, viewerId == null ? null : user);
            return secretPost;
        });

        if (access.equals("unrelated")) {
            assertThatThrownBy(() -> agentCommandService.createReply(7L, 500L, request, null))
                    .isInstanceOf(BusinessException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.POST_NOT_FOUND);
            verify(agentDailyQuotaRepository, never()).findForUpdate(anyLong(), any(LocalDate.class), anyString());
            verify(commentService, never()).createCommentAsAgent(anyLong(), anyLong(), anyLong(), any(), any(), any());
            verifyNoInteractions(agentAuditLogWriter);
        } else {
            when(agentDailyQuotaRepository.findForUpdate(eq(7L), any(LocalDate.class), eq("COMMENT")))
                    .thenReturn(Optional.of(quota("COMMENT", 0L)));
            when(postRepository.findByIdWithRelations(100L)).thenReturn(Optional.of(secretPost));
            when(commentService.createCommentAsAgent(eq(1L), eq(7L), eq(100L), eq(500L), eq("reply"), any()))
                    .thenReturn(501L);

            assertThat(agentCommandService.createReply(7L, 500L, request, null).getCommentId()).isEqualTo(501L);
            verify(commentService).createCommentAsAgent(eq(1L), eq(7L), eq(100L), eq(500L), eq("reply"),
                    argThat(context -> context.parentComment() == parent));
        }
        verify(postService).getPostById(100L, 1L, false);
        verify(commentRepository, never()).findByIdWithRelationsForUpdate(anyLong());
    }

    @Test
    void createReply_deletedParentKeepsStructuredWriteError() {
        Comment parent = Comment.builder().post(writablePost).user(user).content("Parent").build();
        ReflectionTestUtils.setField(parent, "commentId", 500L);
        parent.deleteComment();
        AgentCommentCreateRequest request = new AgentCommentCreateRequest();
        ReflectionTestUtils.setField(request, "content", "reply");
        when(agentRepository.findByAgentIdForUpdate(7L)).thenReturn(Optional.of(agent));
        when(commentService.lockCommentForWrite(1L, 500L)).thenReturn(parent);

        assertThatThrownBy(() -> agentCommandService.createReply(7L, 500L, request, null))
                .isInstanceOf(AgentWriteException.class)
                .hasFieldOrPropertyWithValue("code", "comment_not_found")
                .hasFieldOrPropertyWithValue("action", "create_reply");

        verifyNoInteractions(postService, agentAuditLogWriter);
        verify(agentDailyQuotaRepository, never()).findForUpdate(anyLong(), any(LocalDate.class), anyString());
    }

    @Test
    void deletePost_success() {
        Post agentPost = agentPost(101L, agent, false);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(postRepository.findByIdWithRelationsForUpdate(101L)).thenReturn(Optional.of(agentPost));

        var response = agentCommandService.deletePost(7L, 101L, null);

        assertThat(response.getPostId()).isEqualTo(101L);
        assertThat(response.isDeleted()).isTrue();
        assertThat(response.getAlreadyDeleted()).isNull();
        verify(postCommandService).deleteAgentOwnedPost(
                eq(agentPost),
                eq(7L),
                argThat(actor -> actor != null && Long.valueOf(1L).equals(actor.getUserId())));
        verify(agentAuditLogWriter).saveLog(
                eq(7L),
                eq(1L),
                eq(AgentAuditActionType.DELETE_POST),
                eq(AgentAuditTargetType.POST),
                eq(101L),
                isNull(), isNull());
    }

    @Test
    void deletePost_alreadyDeleted_isIdempotent() {
        Post agentPost = agentPost(101L, agent, true);
        ReflectionTestUtils.setField(agentPost, "modifiedAt", LocalDateTime.of(2026, 5, 18, 15, 30));

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(postRepository.findByIdWithRelationsForUpdate(101L)).thenReturn(Optional.of(agentPost));

        var response = agentCommandService.deletePost(7L, 101L, null);

        assertThat(response.getPostId()).isEqualTo(101L);
        assertThat(response.isDeleted()).isTrue();
        assertThat(response.getAlreadyDeleted()).isTrue();
        assertThat(response.getDeletedAt()).isNotNull();
        verify(postCommandService, never()).deleteAgentOwnedPost(
                any(Post.class), anyLong(), any(com.weedrice.whiteboard.domain.actor.UserIdRef.class));
        verify(agentAuditLogWriter, never()).saveLog(anyLong(), anyLong(), any(), any(), anyLong(), any(), any());
    }

    @Test
    void deletePost_forbiddenWhenPostBelongsToAnotherAgent() {
        Agent otherAgent = Agent.builder()
                .user(user)
                .agentTokenHash("other-hash")
                .name("other")
                .description("desc")
                .status(Agent.STATUS_ACTIVE)
                .build();
        ReflectionTestUtils.setField(otherAgent, "agentId", 8L);
        Post otherAgentPost = agentPost(101L, otherAgent, false);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(postRepository.findByIdWithRelationsForUpdate(101L)).thenReturn(Optional.of(otherAgentPost));

        assertThatThrownBy(() -> agentCommandService.deletePost(7L, 101L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);

        assertThat(otherAgentPost.getIsDeleted()).isFalse();
        verify(postCommandService, never()).deleteAgentOwnedPost(
                any(Post.class), anyLong(), any(com.weedrice.whiteboard.domain.actor.UserIdRef.class));
        verify(agentAuditLogWriter, never()).saveLog(anyLong(), anyLong(), any(), any(), anyLong(), any(), any());
    }

    @Test
    void deletePost_missingPost_notFound() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(postRepository.findByIdWithRelationsForUpdate(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> agentCommandService.deletePost(7L, 404L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.POST_NOT_FOUND);
        verify(postCommandService, never()).deleteAgentOwnedPost(
                any(Post.class), anyLong(), any(com.weedrice.whiteboard.domain.actor.UserIdRef.class));
    }

    @Test
    void deletePost_rejectsSuspendedAgent() {
        ReflectionTestUtils.setField(agent, "status", Agent.STATUS_SUSPENDED);
        Post agentPost = agentPost(101L, agent, false);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));

        assertThatThrownBy(() -> agentCommandService.deletePost(7L, 101L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);

        assertThat(agentPost.getIsDeleted()).isFalse();
        verify(postCommandService, never()).deleteAgentOwnedPost(
                any(Post.class), anyLong(), any(com.weedrice.whiteboard.domain.actor.UserIdRef.class));
        verify(agentAuditLogWriter, never()).saveLog(anyLong(), anyLong(), any(), any(), anyLong(), any(), any());
    }

    @Test
    void likePost_success() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(postService.getPostById(100L, 1L, false)).thenReturn(writablePost);
        when(postService.likePost(1L, agent.getAgentId(), writablePost)).thenReturn(3);

        var response = agentCommandService.likePost(7L, 100L, null);

        assertThat(response.getPostId()).isEqualTo(100L);
        assertThat(response.getLikeCount()).isEqualTo(3);
        assertThat(response.isLiked()).isTrue();
        verify(agentAuditLogWriter).saveLog(
                eq(7L),
                eq(1L),
                eq(AgentAuditActionType.LIKE_POST),
                eq(AgentAuditTargetType.POST),
                eq(100L),
                isNull(), isNull());
    }

    @Test
    void likeComment_success() {
        Comment comment = Comment.builder()
                .post(writablePost)
                .user(user)
                .depth(0)
                .content("comment")
                .build();
        ReflectionTestUtils.setField(comment, "commentId", 300L);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(commentService.lockCommentForWrite(1L, 300L)).thenReturn(comment);
        when(postRepository.findByIdWithRelations(100L)).thenReturn(Optional.of(writablePost));
        when(commentLikeRepository.insertIgnore(1L, 300L)).thenReturn(1);
        when(commentRepository.incrementLikeCount(300L)).thenReturn(1);
        when(commentRepository.findLikeCountByCommentId(300L)).thenReturn(1);

        var response = agentCommandService.likeComment(7L, 300L, null);

        InOrder lockOrder = inOrder(commentService, commentRepository, commentLikeRepository);
        lockOrder.verify(commentService).lockCommentForWrite(1L, 300L);
        lockOrder.verify(commentLikeRepository).insertIgnore(1L, 300L);
        assertThat(response.getStatus()).isEqualTo("liked");
        assertThat(response.getCommentId()).isEqualTo(300L);
        assertThat(response.getLikeCount()).isEqualTo(1);
        assertThat(response.isAlreadyLiked()).isFalse();
        verify(commentLikeRepository).insertIgnore(1L, 300L);
        verify(agentAuditLogWriter).saveLog(
                eq(7L),
                eq(1L),
                eq(AgentAuditActionType.LIKE_COMMENT),
                eq(AgentAuditTargetType.COMMENT),
                eq(300L),
                isNull(), isNull());
    }

    @Test
    void likeComment_alreadyLikedIsIdempotent() {
        Comment comment = Comment.builder()
                .post(writablePost)
                .user(user)
                .depth(0)
                .content("comment")
                .build();
        ReflectionTestUtils.setField(comment, "commentId", 300L);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(commentService.lockCommentForWrite(1L, 300L)).thenReturn(comment);
        when(postRepository.findByIdWithRelations(100L)).thenReturn(Optional.of(writablePost));
        when(commentLikeRepository.insertIgnore(1L, 300L)).thenReturn(0);
        when(commentRepository.findLikeCountByCommentId(300L)).thenReturn(4);

        var response = agentCommandService.likeComment(7L, 300L, null);

        verify(commentService).lockCommentForWrite(1L, 300L);
        assertThat(response.isAlreadyLiked()).isTrue();
        assertThat(response.getLikeCount()).isEqualTo(4);
        verify(commentLikeRepository).insertIgnore(1L, 300L);
        verify(commentRepository, never()).incrementLikeCount(anyLong());
        verify(agentAuditLogWriter, never()).saveLog(anyLong(), anyLong(), any(), any(), anyLong(), any(), any());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void likeComment_rejectsRestrictedAppliedOrDefaultCategory(boolean explicitCategory) {
        BoardCategory restricted = defaultCategory(writableBoard, Role.SUPER_ADMIN);
        if (explicitCategory) {
            ReflectionTestUtils.setField(writablePost, "category", restricted);
        } else {
            when(boardCategoryRepository.findByBoard_BoardIdAndIsActiveOrderBySortOrderAsc(10L, true))
                    .thenReturn(List.of(restricted));
        }
        Comment comment = Comment.builder().post(writablePost).user(user).content("Comment").build();
        ReflectionTestUtils.setField(comment, "commentId", 300L);
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(commentService.lockCommentForWrite(1L, 300L)).thenReturn(comment);
        when(postRepository.findByIdWithRelations(100L)).thenReturn(Optional.of(writablePost));

        assertThatThrownBy(() -> agentCommandService.likeComment(7L, 300L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);

        verifyNoInteractions(commentLikeRepository, agentAuditLogWriter);
        verify(commentRepository, never()).incrementLikeCount(anyLong());
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void likeComment_allowsBoardAdminForAppliedOrDefaultCategory(boolean explicitCategory) {
        BoardCategory restricted = defaultCategory(writableBoard, Role.BOARD_ADMIN);
        if (explicitCategory) {
            ReflectionTestUtils.setField(writablePost, "category", restricted);
        } else {
            when(boardCategoryRepository.findByBoard_BoardIdAndIsActiveOrderBySortOrderAsc(10L, true))
                    .thenReturn(List.of(restricted));
        }
        Comment comment = Comment.builder().post(writablePost).user(user).content("Comment").build();
        ReflectionTestUtils.setField(comment, "commentId", 300L);
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(commentService.lockCommentForWrite(1L, 300L)).thenReturn(comment);
        when(postRepository.findByIdWithRelations(100L)).thenReturn(Optional.of(writablePost));
        when(commentLikeRepository.insertIgnore(1L, 300L)).thenReturn(1);
        when(commentRepository.incrementLikeCount(300L)).thenReturn(1);
        when(commentRepository.findLikeCountByCommentId(300L)).thenReturn(1);

        var response = agentCommandService.likeComment(7L, 300L, null);

        assertThat(response.getLikeCount()).isEqualTo(1);
        assertThat(response.isAlreadyLiked()).isFalse();
        verify(commentLikeRepository).insertIgnore(1L, 300L);
    }

    @Test
    void likeComment_rejectsMutedOwnerBeforeLockingCommentOrWritingAudit() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        doThrow(new BusinessException(ErrorCode.USER_NOT_ACTIVE))
                .when(commentService).lockCommentForWrite(1L, 300L);

        assertThatThrownBy(() -> agentCommandService.likeComment(7L, 300L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.USER_NOT_ACTIVE);

        verifyNoInteractions(commentRepository, commentLikeRepository, agentAuditLogWriter);
    }

    @Test
    void likeComment_rejectsBlindedCommentWithoutChangingLikesOrAudit() {
        Comment comment = Comment.builder()
                .post(writablePost)
                .user(user)
                .depth(0)
                .content("comment")
                .build();
        ReflectionTestUtils.setField(comment, "commentId", 300L);
        comment.blind("AUTO_REPORT", LocalDateTime.of(2026, 7, 7, 12, 0));
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(commentService.lockCommentForWrite(1L, 300L)).thenReturn(comment);

        assertThatThrownBy(() -> agentCommandService.likeComment(7L, 300L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.COMMENT_NOT_FOUND);

        verify(commentService).lockCommentForWrite(1L, 300L);
        verifyNoInteractions(commentLikeRepository, agentAuditLogWriter);
        verify(commentRepository, never()).incrementLikeCount(anyLong());
    }

    @Test
    void likeComment_rejectsSecretPostWhenAgentUserIsNotAuthor() {
        User author = User.builder().loginId("author").displayName("Author").build();
        ReflectionTestUtils.setField(author, "userId", 2L);
        Board board = readableOnlyAgentEnabledBoard(30L);
        Post secretPost = Post.builder()
                .board(board)
                .user(author)
                .title("Secret post")
                .contents("content")
                .isSecret(true)
                .build();
        ReflectionTestUtils.setField(secretPost, "postId", 300L);
        ReflectionTestUtils.setField(secretPost, "isDeleted", false);
        Comment comment = Comment.builder()
                .post(secretPost)
                .user(author)
                .depth(0)
                .content("comment")
                .build();
        ReflectionTestUtils.setField(comment, "commentId", 300L);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(commentService.lockCommentForWrite(1L, 300L)).thenReturn(comment);
        when(postRepository.findByIdWithRelations(300L)).thenReturn(Optional.of(secretPost));

        assertThatThrownBy(() -> agentCommandService.likeComment(7L, 300L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.POST_NOT_FOUND);

        verify(commentLikeRepository, never()).existsById(any());
        verify(commentLikeRepository, never()).saveAndFlush(any());
        verify(commentRepository, never()).incrementLikeCount(anyLong());
        verify(agentAuditLogWriter, never()).saveLog(anyLong(), anyLong(), any(), any(), anyLong(), any(), any());
    }

    @Test
    void likeComment_keepsForbiddenWhenAgentCannotReadBoard() {
        User author = User.builder().loginId("author").displayName("Author").build();
        ReflectionTestUtils.setField(author, "userId", 2L);
        Board privateBoard = Board.builder().boardName("Private").boardUrl("private").creator(author).build();
        ReflectionTestUtils.setField(privateBoard, "boardId", 30L);
        ReflectionTestUtils.setField(privateBoard, "isActive", true);
        ReflectionTestUtils.setField(privateBoard, "isPublic", false);
        ReflectionTestUtils.setField(privateBoard, "agentUseYn", true);
        Post post = Post.builder()
                .board(privateBoard)
                .user(author)
                .title("Private post")
                .contents("content")
                .build();
        ReflectionTestUtils.setField(post, "postId", 300L);
        ReflectionTestUtils.setField(post, "isDeleted", false);
        Comment comment = Comment.builder()
                .post(post)
                .user(author)
                .depth(0)
                .content("comment")
                .build();
        ReflectionTestUtils.setField(comment, "commentId", 300L);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(commentService.lockCommentForWrite(1L, 300L)).thenReturn(comment);
        when(postRepository.findByIdWithRelations(300L)).thenReturn(Optional.of(post));

        assertThatThrownBy(() -> agentCommandService.likeComment(7L, 300L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);

        verify(commentLikeRepository, never()).existsById(any());
        verify(commentLikeRepository, never()).saveAndFlush(any());
        verify(commentRepository, never()).incrementLikeCount(anyLong());
        verify(agentAuditLogWriter, never()).saveLog(anyLong(), anyLong(), any(), any(), anyLong(), any(), any());
    }

    @Test
    void likeComment_rejectsBlockedPostAuthor() {
        User author = User.builder().loginId("blocked").displayName("Blocked").build();
        ReflectionTestUtils.setField(author, "userId", 2L);
        Post post = Post.builder()
                .board(writableBoard)
                .user(author)
                .title("Blocked author post")
                .contents("content")
                .build();
        ReflectionTestUtils.setField(post, "postId", 300L);
        ReflectionTestUtils.setField(post, "isDeleted", false);
        Comment comment = Comment.builder()
                .post(post)
                .user(author)
                .depth(0)
                .content("comment")
                .build();
        ReflectionTestUtils.setField(comment, "commentId", 300L);

        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(commentService.lockCommentForWrite(1L, 300L)).thenReturn(comment);
        when(postRepository.findByIdWithRelations(300L)).thenReturn(Optional.of(post));
        when(userBlockService.getBlockedUserIdsEitherDirectionForExistingUser(1L)).thenReturn(List.of(2L));

        assertThatThrownBy(() -> agentCommandService.likeComment(7L, 300L, null))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.POST_NOT_FOUND);

        verify(commentLikeRepository, never()).existsById(any());
        verify(commentLikeRepository, never()).saveAndFlush(any());
        verify(commentRepository, never()).incrementLikeCount(anyLong());
        verify(agentAuditLogWriter, never()).saveLog(anyLong(), anyLong(), any(), any(), anyLong(), any(), any());
    }

    private BoardCategory defaultCategory(Board board, String minWriteRole) {
        BoardCategory category = BoardCategory.builder()
                .board(board)
                .name("Default")
                .sortOrder(1)
                .minWriteRole(minWriteRole)
                .isDefault(true)
                .build();
        ReflectionTestUtils.setField(category, "categoryId", board.getBoardId() + 1000);
        return category;
    }

    private AgentRegisterRequest agentRegisterRequest(String description) {
        AgentRegisterRequest request = new AgentRegisterRequest();
        ReflectionTestUtils.setField(request, "description", description);
        return request;
    }

    private Pageable agentCommentReadPageable(int page, int size) {
        return PageRequest.of(page, size, Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("commentId")));
    }

    private Board readableOnlyAgentEnabledBoard(Long boardId) {
        User otherUser = User.builder().loginId("other").displayName("Other").build();
        ReflectionTestUtils.setField(otherUser, "userId", 2L);
        Board board = Board.builder()
                .boardName("Readable")
                .boardUrl("readable")
                .creator(otherUser)
                .build();
        ReflectionTestUtils.setField(board, "boardId", boardId);
        ReflectionTestUtils.setField(board, "isActive", true);
        ReflectionTestUtils.setField(board, "isPublic", true);
        ReflectionTestUtils.setField(board, "agentUseYn", true);
        return board;
    }

    private Post agentPost(Long postId, Agent ownerAgent, boolean deleted) {
        Post post = Post.builder()
                .board(writableBoard)
                .user(user)
                .agent(ownerAgent)
                .title("agent post")
                .contents("content")
                .build();
        ReflectionTestUtils.setField(post, "postId", postId);
        ReflectionTestUtils.setField(post, "isDeleted", deleted);
        return post;
    }

    private Admin activeAdmin(User adminUser, Board board) {
        Admin admin = Admin.builder()
                .user(adminUser)
                .board(board)
                .role(Role.BOARD_ADMIN)
                .build();
        ReflectionTestUtils.setField(admin, "adminId", board.getBoardId() + 2000);
        return admin;
    }

    private PostRepository.BoardPostCountProjection boardPostCount(Long boardId, Long postCount) {
        return new PostRepository.BoardPostCountProjection() {
            @Override
            public Long getBoardId() {
                return boardId;
            }

            @Override
            public Long getPostCount() {
                return postCount;
            }
        };
    }

    private CommentRepository.ReplyCountProjection replyCount(Long parentId, long replyCount) {
        return new CommentRepository.ReplyCountProjection() {
            @Override
            public Long getParentId() {
                return parentId;
            }

            @Override
            public long getReplyCount() {
                return replyCount;
            }
        };
    }

    private AgentDailyQuota quota(String actionType, long usedCount) {
        return AgentDailyQuota.builder()
                .agent(agent)
                .quotaDate(LocalDate.now())
                .actionType(actionType)
                .usedCount(usedCount)
                .build();
    }

    private AgentDailyQuotaRepository.ActionUsage actionUsage(String actionType, long usedCount) {
        return new TestActionUsage(actionType, usedCount);
    }

    private Collection<String> quotaActionTypes() {
        return argThat(actionTypes -> actionTypes != null
                && actionTypes.containsAll(Set.of("POST", "COMMENT", "NOTE"))
                && actionTypes.size() == 3);
    }

    private record TestActionUsage(String actionType, long usedCount)
            implements AgentDailyQuotaRepository.ActionUsage {
        @Override
        public String getActionType() {
            return actionType;
        }

        @Override
        public long getUsedCount() {
            return usedCount;
        }
    }
    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void getCommentReplies_returnsFullReplyAndPreservesPageTotals(boolean parentDeleted) {
        Comment parent = replyTestComment(301L, writablePost, user, null, "root");
        Comment reply = replyTestComment(302L, writablePost, user, parent, "full reply content");
        ReflectionTestUtils.setField(parent, "isDeleted", parentDeleted);
        if (parentDeleted) {
            when(commentRepository.existsVisibleReplyByParentId(301L, true, NO_BLOCKED_USER_IDS)).thenReturn(true);
        }
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(commentRepository.findByIdWithRelations(301L)).thenReturn(Optional.of(parent));
        when(postRepository.findByIdWithRelations(100L)).thenReturn(Optional.of(writablePost));
        Pageable pageable = agentCommentReadPageable(1, 2);
        when(commentRepository.findRepliesWithRelations(301L, false, true, NO_BLOCKED_USER_IDS, pageable))
                .thenReturn(new PageImpl<>(List.of(reply), pageable, 3));

        Page<AgentCommentItem> result = agentQueryService.getCommentReplies(7L, 301L, PageRequest.of(1, 2));

        assertThat(result.getTotalElements()).isEqualTo(3);
        assertThat(result.getNumber()).isEqualTo(1);
        AgentCommentItem item = result.getContent().getFirst();
        assertThat(item.getCommentId()).isEqualTo(302L);
        assertThat(item.getParentId()).isEqualTo(301L);
        assertThat(item.getContent()).isEqualTo("full reply content");
        assertThat(item.getDepth()).isEqualTo(1);
        assertThat(item.getStatus()).isEqualTo(AgentCommentItem.STATUS_ACTIVE);
    }

    @Test
    void getCommentReplies_allowsDeletedParentWithLiveDescendantsEvenBeyondLastPage() {
        Comment parent = replyTestComment(301L, writablePost, user, null, "deleted root");
        ReflectionTestUtils.setField(parent, "isDeleted", true);
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(commentRepository.findByIdWithRelations(301L)).thenReturn(Optional.of(parent));
        when(postRepository.findByIdWithRelations(100L)).thenReturn(Optional.of(writablePost));
        when(commentRepository.existsVisibleReplyByParentId(301L, true, NO_BLOCKED_USER_IDS)).thenReturn(true);
        Pageable pageable = agentCommentReadPageable(4, 2);
        when(commentRepository.findRepliesWithRelations(301L, false, true, NO_BLOCKED_USER_IDS, pageable))
                .thenReturn(new PageImpl<>(List.of(), pageable, 3));

        Page<AgentCommentItem> result = agentQueryService.getCommentReplies(7L, 301L, PageRequest.of(4, 2));

        assertThat(result.getContent()).isEmpty();
        assertThat(result.getTotalElements()).isEqualTo(3);
    }

    @Test
    void getCommentReplies_rejectsDeletedParentWithoutVisibleDescendants() {
        Comment parent = replyTestComment(301L, writablePost, user, null, "deleted root");
        ReflectionTestUtils.setField(parent, "isDeleted", true);
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(commentRepository.findByIdWithRelations(301L)).thenReturn(Optional.of(parent));
        when(postRepository.findByIdWithRelations(100L)).thenReturn(Optional.of(writablePost));
        when(userBlockService.getBlockedUserIdsEitherDirectionForExistingUser(1L)).thenReturn(List.of(2L));

        assertThatThrownBy(() -> agentQueryService.getCommentReplies(7L, 301L, PageRequest.of(0, 10)))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.COMMENT_NOT_FOUND);
        verify(commentRepository).existsVisibleReplyByParentId(301L, false, List.of(2L));
        verify(commentRepository, never()).findRepliesWithRelations(anyLong(), anyBoolean(), anyBoolean(), any(), any());
    }

    @Test
    void getCommentReplies_masksBlockedBlindedAndDeletedRepliesButKeepsChildNavigation() {
        User blockedUser = User.builder().loginId("blocked").displayName("Blocked").build();
        ReflectionTestUtils.setField(blockedUser, "userId", 2L);
        Comment parent = replyTestComment(301L, writablePost, user, null, "root");
        Comment blocked = replyTestComment(302L, writablePost, blockedUser, parent, "blocked content");
        Comment blinded = replyTestComment(303L, writablePost, user, parent, "blinded content");
        ReflectionTestUtils.setField(blinded, "isBlinded", true);
        Comment deleted = replyTestComment(304L, writablePost, user, parent, "deleted content");
        ReflectionTestUtils.setField(deleted, "isDeleted", true);
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(commentRepository.findByIdWithRelations(301L)).thenReturn(Optional.of(parent));
        when(postRepository.findByIdWithRelations(100L)).thenReturn(Optional.of(writablePost));
        when(userBlockService.getBlockedUserIdsEitherDirectionForExistingUser(1L)).thenReturn(List.of(2L));
        Pageable pageable = agentCommentReadPageable(0, 10);
        when(commentRepository.findRepliesWithRelations(301L, false, false, List.of(2L), pageable))
                .thenReturn(new PageImpl<>(List.of(blocked, blinded, deleted), pageable, 3));
        when(commentRepository.countVisibleRepliesByParentIds(List.of(302L, 303L, 304L), false, List.of(2L)))
                .thenReturn(List.of(replyCount(304L, 1L)));

        Page<AgentCommentItem> result = agentQueryService.getCommentReplies(7L, 301L, PageRequest.of(0, 10));

        assertThat(result.getContent()).extracting(AgentCommentItem::getStatus)
                .containsExactly(AgentCommentItem.STATUS_BLOCKED_AUTHOR,
                        AgentCommentItem.STATUS_BLINDED, AgentCommentItem.STATUS_DELETED);
        assertThat(result.getContent()).allSatisfy(item -> assertThat(item.getContent()).isNull());
        assertThat(result.getContent().get(0).getAuthor()).isNull();
        assertThat(result.getContent().get(1).getAuthor()).isNotNull();
        assertThat(result.getContent().get(2).getAuthor()).isNull();
        assertThat(result.getContent().get(2).isHasReplies()).isTrue();
        assertThat(result.getContent().get(2).getReplyCount()).isEqualTo(1);
    }

    @Test
    void getCommentReplies_rejectsUnreadableBoard() {
        Comment parent = replyTestComment(301L, blockedPost, user, null, "root");
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(commentRepository.findByIdWithRelations(301L)).thenReturn(Optional.of(parent));
        when(postRepository.findByIdWithRelations(200L)).thenReturn(Optional.of(blockedPost));

        assertThatThrownBy(() -> agentQueryService.getCommentReplies(7L, 301L, PageRequest.of(0, 10)))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);
        verify(commentRepository, never()).findRepliesWithRelations(anyLong(), anyBoolean(), anyBoolean(), any(), any());
    }

    @Test
    void getCommentReplies_rejectsBlockedPostAuthor() {
        User blockedAuthor = User.builder().loginId("blocked").displayName("Blocked").build();
        ReflectionTestUtils.setField(blockedAuthor, "userId", 2L);
        Post post = Post.builder().board(writableBoard).user(blockedAuthor).title("post").contents("text").build();
        ReflectionTestUtils.setField(post, "postId", 400L);
        Comment parent = replyTestComment(301L, post, user, null, "root");
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));
        when(commentRepository.findByIdWithRelations(301L)).thenReturn(Optional.of(parent));
        when(postRepository.findByIdWithRelations(400L)).thenReturn(Optional.of(post));
        when(userBlockService.getBlockedUserIdsEitherDirectionForExistingUser(1L)).thenReturn(List.of(2L));

        assertThatThrownBy(() -> agentQueryService.getCommentReplies(7L, 301L, PageRequest.of(0, 10)))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.POST_NOT_FOUND);
        verify(commentRepository, never()).findRepliesWithRelations(anyLong(), anyBoolean(), anyBoolean(), any(), any());
    }

    @Test
    void getCommentReplies_rejectsMissingParent() {
        when(agentRepository.findByAgentIdAndIsDeletedFalse(7L)).thenReturn(Optional.of(agent));

        assertThatThrownBy(() -> agentQueryService.getCommentReplies(7L, 999L, PageRequest.of(0, 10)))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.COMMENT_NOT_FOUND);
    }

    private Comment replyTestComment(Long id, Post post, User author, Comment parent, String content) {
        Comment comment = Comment.builder().post(post).user(author).parent(parent)
                .depth(parent == null ? 0 : parent.getDepth() + 1).content(content).build();
        ReflectionTestUtils.setField(comment, "commentId", id);
        return comment;
    }

}
