package com.roomscanner.cp.account.controller;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import com.roomscanner.cp.account.service.ProfileInternalApi;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockPart;
import org.springframework.web.multipart.MultipartException;

class ProfileUploadFailureTest {
    @Test
    void temporaryFileMustCloseBeforeTheProfileCanChange() {
        var profiles = mock(ProfileInternalApi.class);
        var controller = new ProfileController(profiles);
        var request = new MockHttpServletRequest();
        request.setContentType("multipart/form-data; boundary=test");
        request.addPart(new MockPart("file", "test.png", new byte[]{1}) {
            @Override
            public InputStream getInputStream() {
                return new ByteArrayInputStream(new byte[]{1}) {
                    @Override
                    public void close() throws IOException {
                        throw new IOException("temporary storage unavailable");
                    }
                };
            }
        });

        assertThatThrownBy(() -> controller.upload(UUID.randomUUID()::toString, request))
                .isInstanceOf(MultipartException.class).hasCauseInstanceOf(IOException.class);
        verifyNoInteractions(profiles);
    }
}
