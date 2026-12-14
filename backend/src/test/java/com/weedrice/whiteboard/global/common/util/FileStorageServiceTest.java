package com.weedrice.whiteboard.global.common.util;

import com.weedrice.whiteboard.global.exception.BusinessException;
import com.weedrice.whiteboard.global.exception.ErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import software.amazon.awssdk.core.ResponseInputStream;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.IOException;
import java.io.InputStream;
import org.springframework.test.util.ReflectionTestUtils;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FileStorageServiceTest {

    @Mock
    private S3Client s3Client;

    @InjectMocks
    private FileStorageService fileStorageService;

    private String bucket = "test-bucket";

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(fileStorageService, "bucket", bucket);
    }

    @Test
    @DisplayName("파일 저장 성공")
    void storeFile_success() throws IOException {
        // given
        MockMultipartFile file = spy(new MockMultipartFile("file", "test.jpg", "image/jpg", "content".getBytes()));
        InputStream contents = mock(InputStream.class);
        doReturn(contents).when(file).getInputStream();
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class))).thenReturn(null);

        // when
        String fileName = fileStorageService.storeFile(file, "image/jpeg");

        // then
        assertThat(fileName).isNotNull();
        assertThat(fileName).endsWith(".jpg");
        ArgumentCaptor<PutObjectRequest> requestCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(requestCaptor.capture(), any(RequestBody.class));
        verify(contents).close();
        assertThat(requestCaptor.getValue().contentType()).isEqualTo("image/jpeg");
    }

    @Test
    void storeBytesAs_success() {
        byte[] contents = "image".getBytes();
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class))).thenReturn(null);

        fileStorageService.storeBytesAs(contents, "image/jpeg", "variants/1/thumbnail.jpg");

        ArgumentCaptor<PutObjectRequest> requestCaptor = ArgumentCaptor.forClass(PutObjectRequest.class);
        verify(s3Client).putObject(requestCaptor.capture(), any(RequestBody.class));
        assertThat(requestCaptor.getValue().bucket()).isEqualTo(bucket);
        assertThat(requestCaptor.getValue().key()).isEqualTo("variants/1/thumbnail.jpg");
        assertThat(requestCaptor.getValue().contentType()).isEqualTo("image/jpeg");
    }

    @Test
    @DisplayName("파일 저장 실패 - S3 오류")
    void storeFile_failure() throws IOException {
        // given
        MockMultipartFile file = spy(new MockMultipartFile("file", "test.txt", "text/plain", "content".getBytes()));
        InputStream contents = mock(InputStream.class);
        doReturn(contents).when(file).getInputStream();
        // Simulating SdkClientException or general Exception during S3 putObject
        when(s3Client.putObject(any(PutObjectRequest.class), any(RequestBody.class))).thenThrow(new RuntimeException("S3 Error"));

        // when & then
        assertThatThrownBy(() -> fileStorageService.storeFile(file, "text/plain"))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FILE_UPLOAD_ERROR)
                .hasMessage(ErrorCode.FILE_UPLOAD_ERROR.getMessage())
                .hasMessageNotContaining("S3 Error");
        verify(contents).close();
    }

    @Test
    @DisplayName("파일 로드 성공")
    void loadFile_success() throws IOException {
        // given
        String fileName = "test.txt";
        // Mock a ResponseInputStream that returns a valid stream
        @SuppressWarnings("unchecked")
        ResponseInputStream<GetObjectResponse> mockResponseStream = mock(ResponseInputStream.class);
        when(mockResponseStream.read()).thenReturn(1, 2, -1); // Return some bytes then EOF
        
        when(s3Client.getObject(any(GetObjectRequest.class))).thenReturn(mockResponseStream);

        // when
        InputStream resultStream = fileStorageService.loadFile(fileName);

        // then
        assertThat(resultStream).isNotNull();
        verify(s3Client).getObject(any(GetObjectRequest.class));
        // Additional check: ensure stream can be read (at least one byte)
        assertThat(resultStream.read()).isNotEqualTo(-1);
    }

    @Test
    @DisplayName("missing S3 object maps to not found")
    void loadFile_missingObject_notFound() {
        String fileName = "nonexistent.txt";
        when(s3Client.getObject(any(GetObjectRequest.class))).thenThrow(NoSuchKeyException.builder().build());

        assertThatThrownBy(() -> fileStorageService.loadFile(fileName))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("S3 404 service error maps to not found")
    void loadFile_s3NotFoundStatus_notFound() {
        String fileName = "nonexistent.txt";
        S3Exception exception = mock(S3Exception.class);
        when(exception.statusCode()).thenReturn(404);
        when(s3Client.getObject(any(GetObjectRequest.class))).thenThrow(exception);

        assertThatThrownBy(() -> fileStorageService.loadFile(fileName))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.NOT_FOUND);
    }

    @Test
    @DisplayName("S3 non-404 service error maps to file load error")
    void loadFile_s3ServiceError_fileLoadError() {
        String fileName = "test.txt";
        S3Exception exception = mock(S3Exception.class);
        when(exception.statusCode()).thenReturn(403);
        when(s3Client.getObject(any(GetObjectRequest.class))).thenThrow(exception);

        assertThatThrownBy(() -> fileStorageService.loadFile(fileName))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FILE_LOAD_ERROR)
                .hasMessage(ErrorCode.FILE_LOAD_ERROR.getMessage())
                .hasMessageNotContaining(fileName);
    }

    @Test
    @DisplayName("S3 client error maps to file load error")
    void loadFile_s3ClientError_fileLoadError() {
        String fileName = "test.txt";
        when(s3Client.getObject(any(GetObjectRequest.class))).thenThrow(SdkClientException.create("network"));

        assertThatThrownBy(() -> fileStorageService.loadFile(fileName))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FILE_LOAD_ERROR);
    }

    @Test
    @DisplayName("unexpected load error maps to file load error")
    void loadFile_unexpectedError_fileLoadError() {
        String fileName = "test.txt";
        when(s3Client.getObject(any(GetObjectRequest.class))).thenThrow(new RuntimeException("S3 Error"));

        assertThatThrownBy(() -> fileStorageService.loadFile(fileName))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FILE_LOAD_ERROR);
    }

    @Test
    @DisplayName("파일 삭제 성공")
    void deleteFile_success() {
        // given
        String fileName = "test.txt";
        when(s3Client.deleteObject(any(DeleteObjectRequest.class))).thenReturn(null);

        // when
        fileStorageService.deleteFile(fileName);

        // then
        verify(s3Client).deleteObject(any(DeleteObjectRequest.class));
    }

    @Test
    @DisplayName("파일 삭제 실패는 예외를 전파하지 않고 조용히 처리한다")
    void deleteFile_failureDoesNotThrow() {
        // given
        String fileName = "fail.txt";
        when(s3Client.deleteObject(any(DeleteObjectRequest.class))).thenThrow(new RuntimeException("S3 Delete Error"));

        // when
        Throwable thrown = catchThrowable(() -> fileStorageService.deleteFile(fileName));

        // then
        assertThat(thrown).isNull();
        verify(s3Client).deleteObject(any(DeleteObjectRequest.class));
    }

    @Test
    void deleteFileOrThrow_hidesStorageDetails() {
        String fileName = "secret/path/fail.txt";
        when(s3Client.deleteObject(any(DeleteObjectRequest.class))).thenThrow(new RuntimeException("S3 Delete Error"));

        assertThatThrownBy(() -> fileStorageService.deleteFileOrThrow(fileName))
                .isInstanceOf(BusinessException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.FILE_DELETE_ERROR)
                .hasMessage(ErrorCode.FILE_DELETE_ERROR.getMessage())
                .hasMessageNotContaining(fileName)
                .hasMessageNotContaining("S3 Delete Error");
    }
}
