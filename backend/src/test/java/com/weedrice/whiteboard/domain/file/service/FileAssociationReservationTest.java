package com.weedrice.whiteboard.domain.file.service;

import com.weedrice.whiteboard.domain.file.entity.File;
import com.weedrice.whiteboard.domain.emoticon.entity.EmoticonImage;
import com.weedrice.whiteboard.domain.emoticon.entity.EmoticonMaster;
import com.weedrice.whiteboard.domain.file.entity.FileStorageStatus;
import com.weedrice.whiteboard.domain.file.repository.FileRepository;
import com.weedrice.whiteboard.domain.post.scheduled.repository.ScheduledPostFileRepository;
import com.weedrice.whiteboard.domain.post.scheduled.service.ScheduledPostFileService;
import com.weedrice.whiteboard.domain.user.entity.User;
import com.weedrice.whiteboard.global.config.QuerydslConfig;
import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.context.jdbc.Sql;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(QuerydslConfig.class)
@Sql("/fixtures/emoticon-masters.sql")
class FileAssociationReservationTest {

    @Autowired private TestEntityManager entityManager;
    @Autowired private FileRepository fileRepository;
    @Autowired private ScheduledPostFileRepository reservationRepository;

    private FileAssociationService service;
    private ScheduledPostFileService reservations;
    private User owner;

    @BeforeEach
    void setUp() {
        owner = User.builder().loginId("reservation-owner").email("reservation-owner@example.test")
                .password("test-only").displayName("Reservation owner").build();
        entityManager.persistAndFlush(owner);
        service = new FileAssociationService(fileRepository, null, null, Clock.systemUTC());
        ReflectionTestUtils.setField(service, "entityManager", entityManager.getEntityManager());
        reservations = new ScheduledPostFileService(fileRepository, reservationRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"post", "draft", "batch", "USER_PROFILE", "BOARD_ICON", "EMOTICON_IMAGE"})
    void unrelatedTargetsCannotClaimReservedTemporaryFile(String target) {
        File file = file(null, null);
        reserve(file, null);

        assertThatThrownBy(() -> associate(target, List.of(file.getFileId())))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FILE_ALREADY_ASSOCIATED);

        entityManager.flush();
        entityManager.clear();
        assertThat(fileRepository.findById(file.getFileId()).orElseThrow().isUnassociated()).isTrue();
        assertThat(reservationRepository.existsByIdFileIdAndIdScheduledPostIdNot(file.getFileId(), 0L)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void onlyTheMatchingPublicationCanAttachAndRepeatTheAssociation(boolean fromDraft) {
        Long draftId = fromDraft ? 55L : null;
        File file = file(draftId, fromDraft ? FileRelatedType.DRAFT_POST : null);
        reserve(file, draftId);

        service.attachFilesToPost(List.of(file.getFileId()), owner.getUserId(), 100L, draftId, 77L);
        service.attachFilesToPost(List.of(file.getFileId()), owner.getUserId(), 100L, draftId, 77L);
        assertThat(file.isAssociatedWith(100L, FileRelatedType.POST_CONTENT)).isTrue();
        assertThat(file.getStorageStatus()).isEqualTo(FileStorageStatus.ACTIVE);
        assertThatThrownBy(() -> service.attachFilesToPost(List.of(file.getFileId()), owner.getUserId(), 100L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FILE_ALREADY_ASSOCIATED);

        reservations.removeReferences(77L);
        service.attachFilesToPost(List.of(file.getFileId()), owner.getUserId(), 100L);
        assertThat(file.isAssociatedWith(100L, FileRelatedType.POST_CONTENT)).isTrue();
    }

    @Test
    void draftUndoKeepsOmittedFilesUntilPublicationCleansOnlyUnpublishedImages() {
        File restored = file(55L, FileRelatedType.DRAFT_POST);
        File omitted = file(55L, FileRelatedType.DRAFT_POST);
        service.syncDraftFiles(List.of(), owner.getUserId(), 55L);
        entityManager.flush();
        entityManager.clear();

        assertThat(fileRepository.findById(restored.getFileId()).orElseThrow().getStorageStatus())
                .isEqualTo(FileStorageStatus.ACTIVE);
        assertThat(service.retainValidDraftFileIds(List.of(restored.getFileId()), owner.getUserId(), 55L))
                .containsExactly(restored.getFileId());
        service.syncDraftFiles(List.of(restored.getFileId()), owner.getUserId(), 55L);
        service.attachFilesToPost(List.of(restored.getFileId()), owner.getUserId(), 100L, 55L);
        service.markDraftFilesDeletionPending(55L);
        entityManager.flush();
        entityManager.clear();

        File published = fileRepository.findById(restored.getFileId()).orElseThrow();
        assertThat(published.isAssociatedWith(100L, FileRelatedType.POST_CONTENT)).isTrue();
        assertThat(published.getStorageStatus()).isEqualTo(FileStorageStatus.ACTIVE);
        assertThat(fileRepository.findById(omitted.getFileId()).orElseThrow().getStorageStatus())
                .isEqualTo(FileStorageStatus.PENDING_DELETE);
    }

    @Test
    void anotherPublicationCannotClaimTheReservation() {
        File file = file(null, null);
        reserve(file, null);

        assertThatThrownBy(() -> service.attachFilesToPost(
                List.of(file.getFileId()), owner.getUserId(), 100L, null, 88L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FILE_ALREADY_ASSOCIATED);
        assertThat(file.isUnassociated()).isTrue();
    }

    @Test
    void cancellationReleasesTheFileForAnOrdinaryPost() {
        File file = file(null, null);
        reserve(file, null);
        reservations.removeReferences(77L);

        service.attachFilesToPost(List.of(file.getFileId()), owner.getUserId(), 100L);

        entityManager.flush();
        entityManager.clear();
        assertThat(fileRepository.findById(file.getFileId()).orElseThrow()
                .isAssociatedWith(100L, FileRelatedType.POST_CONTENT)).isTrue();
    }

    @Test
    void draftRetentionExcludesReservedFilesAndPreservesTheRemainingOrder() {
        File temporary = file(null, null);
        File reserved = file(null, null);
        File draft = file(55L, FileRelatedType.DRAFT_POST);
        reserve(reserved, null);

        assertThat(service.retainValidDraftFileIds(
                List.of(draft.getFileId(), reserved.getFileId(), temporary.getFileId()), owner.getUserId(), 55L))
                .containsExactly(draft.getFileId(), temporary.getFileId());
    }

    @ParameterizedTest
    @ValueSource(strings = {"post", "draft", "batch"})
    void aReservedFileRejectsTheWholeBatchBeforeAnyOtherFileMoves(String target) {
        File temporary = file(null, null);
        File reserved = file(null, null);
        reserve(reserved, null);

        assertThatThrownBy(() -> associate(target, List.of(temporary.getFileId(), reserved.getFileId())))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FILE_ALREADY_ASSOCIATED);
        entityManager.flush();
        entityManager.clear();
        assertThat(fileRepository.findById(temporary.getFileId()).orElseThrow().isUnassociated()).isTrue();
        assertThat(fileRepository.findById(reserved.getFileId()).orElseThrow().isUnassociated()).isTrue();
    }

    @Test
    void ownershipAndStorageChecksRemainAheadOfReservationErrors() {
        File reserved = file(null, null);
        reserve(reserved, null);
        assertThatThrownBy(() -> service.attachFilesToPost(List.of(reserved.getFileId()), 999L, 100L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);
        reserved.markDeletionPending(LocalDateTime.now());
        entityManager.flush();
        assertThatThrownBy(() -> service.attachFilesToPost(List.of(reserved.getFileId()), owner.getUserId(), 100L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.NOT_FOUND);
    }

    @Test
    void singleImageEditAttachesReplacesAndRemovesOnlyTheSelectedImage() {
        File first = file(null, null);
        File next = file(null, null);
        File unrelated = entityManager.persistAndFlush(File.builder().originalName("other.txt")
                .filePath("test/other.txt").fileSize(100L).mimeType("text/plain").uploader(owner)
                .relatedId(100L).relatedType(FileRelatedType.POST_CONTENT).build());

        assertThat(service.editSinglePostImage(owner.getUserId(), 100L, first.getFileId(), false)).isNull();
        assertThat(service.editSinglePostImage(owner.getUserId(), 100L, null, false)).isEqualTo(first.getFileId());
        assertThat(first.getStorageStatus()).isEqualTo(FileStorageStatus.ACTIVE);
        assertThat(service.editSinglePostImage(owner.getUserId(), 100L, next.getFileId(), false))
                .isEqualTo(first.getFileId());
        assertThat(first.getStorageStatus()).isEqualTo(FileStorageStatus.PENDING_DELETE);
        assertThat(next.isAssociatedWith(100L, FileRelatedType.POST_CONTENT)).isTrue();
        assertThat(service.editSinglePostImage(owner.getUserId(), 100L, null, true)).isEqualTo(next.getFileId());
        entityManager.flush();
        entityManager.clear();
        assertThat(fileRepository.findById(next.getFileId()).orElseThrow().getStorageStatus())
                .isEqualTo(FileStorageStatus.PENDING_DELETE);
        assertThat(fileRepository.findById(unrelated.getFileId()).orElseThrow().getStorageStatus())
                .isEqualTo(FileStorageStatus.ACTIVE);
    }

    @Test
    void singleImageEditCannotTakeAnUnassociatedLegacyEmoticon() {
        File original = file(100L, FileRelatedType.POST_CONTENT);
        File legacy = file(null, null);
        var pack = entityManager.persist(EmoticonMaster.builder().creator(owner)
                .name("Post emoticons").tags(List.of()).build());
        pack.addImage(EmoticonImage.builder().imageUrl("/api/v1/files/" + legacy.getFileId()).sortOrder(0).build());
        entityManager.flush();

        assertThatThrownBy(() -> service.editSinglePostImage(owner.getUserId(), 100L, legacy.getFileId(), false))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FILE_ALREADY_ASSOCIATED);
        assertThat(original.getStorageStatus()).isEqualTo(FileStorageStatus.ACTIVE);
        assertThat(legacy.isUnassociated()).isTrue();
    }

    @Test
    void singleImageEditPreservesOriginalWhenUploaderOrFileTypeIsInvalid() {
        File original = file(100L, FileRelatedType.POST_CONTENT);
        User other = entityManager.persistAndFlush(User.builder().loginId("other-agent")
                .email("other-agent@example.test").password("test-only").displayName("Other").build());
        File foreign = entityManager.persistAndFlush(File.builder().originalName("other.png")
                .filePath("test/other.png").fileSize(100L).mimeType("image/png").uploader(other).build());
        File nonImage = entityManager.persistAndFlush(File.builder().originalName("other.txt")
                .filePath("test/other.txt").fileSize(100L).mimeType("text/plain").uploader(owner).build());

        assertThatThrownBy(() -> service.editSinglePostImage(owner.getUserId(), 100L, foreign.getFileId(), false))
                .isInstanceOf(BusinessException.class).hasFieldOrPropertyWithValue("errorCode", ErrorCode.FORBIDDEN);
        assertThatThrownBy(() -> service.editSinglePostImage(owner.getUserId(), 100L, nonImage.getFileId(), false))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_FILE_TYPE);
        assertThat(original.getStorageStatus()).isEqualTo(FileStorageStatus.ACTIVE);
        assertThat(foreign.isUnassociated()).isTrue();
        assertThat(nonImage.isUnassociated()).isTrue();
    }

    @Test
    void singleImageEditRejectsAmbiguousAttachmentsAndUnusableReplacementsBeforeRemovingTheOriginal() {
        File original = file(100L, FileRelatedType.POST_CONTENT);
        File inUse = file(200L, FileRelatedType.POST_CONTENT);
        File reserved = file(null, null);
        reserve(reserved, null);
        for (File unavailable : List.of(inUse, reserved)) {
            assertThatThrownBy(() -> service.editSinglePostImage(owner.getUserId(), 100L,
                    unavailable.getFileId(), false))
                    .isInstanceOf(BusinessException.class)
                    .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FILE_ALREADY_ASSOCIATED);
        }
        assertThatThrownBy(() -> service.editSinglePostImage(owner.getUserId(), 100L, 99999L, false))
                .isInstanceOf(BusinessException.class).hasFieldOrPropertyWithValue("errorCode", ErrorCode.NOT_FOUND);
        File second = file(100L, FileRelatedType.POST_CONTENT);
        assertThatThrownBy(() -> service.editSinglePostImage(owner.getUserId(), 100L, null, true))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.INVALID_INPUT_VALUE);
        assertThat(original.getStorageStatus()).isEqualTo(FileStorageStatus.ACTIVE);
        assertThat(second.getStorageStatus()).isEqualTo(FileStorageStatus.ACTIVE);
    }

    @Test
    void syncQueryLocksRequestedAndExistingFilesTogetherInIdOrder() {
        File requestedFirst = file(null, null);
        File existing = file(100L, FileRelatedType.POST_CONTENT);
        File requestedLast = file(null, null);

        assertThat(fileRepository.findActiveForAssociationForUpdate(
                List.of(requestedLast.getFileId(), requestedFirst.getFileId()), 100L, FileRelatedType.POST_CONTENT))
                .extracting(File::getFileId)
                .containsExactly(requestedFirst.getFileId(), existing.getFileId(), requestedLast.getFileId());
    }

    @Test
    void lockingRefreshRejectsAFileWhoseEarlierManagedStateIsStale() {
        File file = file(null, null);
        fileRepository.associateIfUnassociated(file.getFileId(), owner.getUserId(), 200L, FileRelatedType.POST_CONTENT);
        assertThat(file.isUnassociated()).isTrue();

        assertThatThrownBy(() -> service.attachFilesToPost(List.of(file.getFileId()), owner.getUserId(), 100L))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FILE_ALREADY_ASSOCIATED);
        assertThat(file.isAssociatedWith(200L, FileRelatedType.POST_CONTENT)).isTrue();
    }

    private File file(Long relatedId, String relatedType) {
        File file = File.builder().originalName("reserved.jpg").filePath("test/reserved.jpg")
                .fileSize(100L).mimeType("image/jpeg").uploader(owner)
                .relatedId(relatedId).relatedType(relatedType).build();
        return entityManager.persistAndFlush(file);
    }

    private void reserve(File file, Long draftId) {
        reservations.replaceReferences(77L, owner.getUserId(), draftId, List.of(file.getFileId()));
    }

    private void associate(String target, List<Long> fileIds) {
        switch (target) {
            case "post" -> service.attachFilesToPost(fileIds, owner.getUserId(), 100L);
            case "draft" -> service.syncDraftFiles(fileIds, owner.getUserId(), 55L);
            case "batch" -> service.associateFilesWithEntity(fileIds, owner.getUserId(), 100L, FileRelatedType.EMOTICON_IMAGE);
            default -> service.associateFileWithEntity(fileIds.getFirst(), owner.getUserId(), 100L, target);
        }
    }
}
