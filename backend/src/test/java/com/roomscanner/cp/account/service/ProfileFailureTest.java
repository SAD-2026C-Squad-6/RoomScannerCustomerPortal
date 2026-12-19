package com.roomscanner.cp.account.service;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

import com.roomscanner.cp.account.dto.ProfileData.Upload;
import com.roomscanner.cp.account.repository.AvatarStore;
import com.roomscanner.cp.account.repository.IdentityRepository;
import com.roomscanner.cp.account.repository.ProfileRepository;
import com.roomscanner.cp.shared.error.ApiException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.support.TransactionTemplate;

class ProfileFailureTest {
    @Test
    void discardUnreferencedUploadOnlyWhenTransactionDefinitelyNeverStarted() {
        var owner = UUID.randomUUID();
        var repository = mock(ProfileRepository.class);
        var storage = mock(AvatarStore.class);
        var tx = mock(TransactionTemplate.class);
        var processor = mock(AvatarProcessor.class);
        var profile = new ProfileService(repository, mock(IdentityRepository.class), storage,
                mock(PassportCipher.class), tx, processor);
        var upload = new Upload("test.png", "image/png", new byte[]{1});
        var jpeg = new byte[]{2};
        when(repository.find(owner, false)).thenReturn(Optional.of(mock(ProfileRepository.Row.class)));
        when(processor.jpeg(upload)).thenReturn(jpeg);
        when(storage.put(owner, jpeg)).thenReturn("aborted", "uncertain");
        when(tx.execute(any())).thenThrow(new CannotCreateTransactionException("no connection"))
                .thenThrow(new TransactionSystemException("commit result unknown"));

        assertThatThrownBy(() -> profile.upload(owner, upload)).isInstanceOf(ApiException.class);
        verify(storage).discard("aborted");
        assertThatThrownBy(() -> profile.upload(owner, upload)).isInstanceOf(TransactionSystemException.class);
        verify(storage, never()).discard("uncertain");
    }
}
