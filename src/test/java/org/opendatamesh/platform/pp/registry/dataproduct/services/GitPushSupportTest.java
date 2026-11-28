package org.opendatamesh.platform.pp.registry.dataproduct.services;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.opendatamesh.platform.git.exceptions.GitOperationException;
import org.opendatamesh.platform.git.git.GitOperation;
import org.opendatamesh.platform.pp.registry.exceptions.ResourceConflictException;

import java.io.File;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

class GitPushSupportTest {

    private final GitOperation gitOperation = Mockito.mock(GitOperation.class);
    private final File repository = new File("repo");

    @Test
    void whenBranchPushSucceedsThenNoException() {
        assertThatCode(() -> GitPushSupport.pushBranch(gitOperation, repository, "main")).doesNotThrowAnyException();
        verify(gitOperation).pushBranch(repository, "main");
    }

    @Test
    void whenRemoteRejectsBranchUpdateThenThrowConflict() {
        doThrow(new GitOperationException("pushBranch",
                "Remote rejected update for refs/heads/main: REJECTED_NONFASTFORWARD"))
                .when(gitOperation).pushBranch(repository, "main");

        assertThatThrownBy(() -> GitPushSupport.pushBranch(gitOperation, repository, "main"))
                .isInstanceOf(ResourceConflictException.class)
                .hasMessageContaining("rejected")
                .hasMessageContaining("REJECTED_NONFASTFORWARD");
    }

    @Test
    void whenBranchPushFailsForOtherReasonsThenRethrowGitOperationException() {
        doThrow(new GitOperationException("pushBranch", "Failed to push branch: connection refused"))
                .when(gitOperation).pushBranch(repository, "main");

        assertThatThrownBy(() -> GitPushSupport.pushBranch(gitOperation, repository, "main"))
                .isInstanceOf(GitOperationException.class);
    }

    @Test
    void whenRemoteRejectsTagThenThrowConflict() {
        doThrow(new GitOperationException("pushTag",
                "Remote rejected update for refs/tags/v1.0.0: REJECTED_ALREADY_EXISTS"))
                .when(gitOperation).pushTag(repository, "v1.0.0");

        assertThatThrownBy(() -> GitPushSupport.pushTag(gitOperation, repository, "v1.0.0"))
                .isInstanceOf(ResourceConflictException.class)
                .hasMessageContaining("v1.0.0");
    }
}
