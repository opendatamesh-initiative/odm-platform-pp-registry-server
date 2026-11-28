package org.opendatamesh.platform.pp.registry.dataproduct.services;

import org.opendatamesh.platform.git.exceptions.GitOperationException;
import org.opendatamesh.platform.git.git.GitOperation;
import org.opendatamesh.platform.pp.registry.exceptions.ResourceConflictException;

import java.io.File;

/**
 * Pushes a single branch or tag and reports remote rejections (e.g. non-fast-forward updates or an
 * already existing tag) as {@link ResourceConflictException} instead of silently succeeding.
 */
final class GitPushSupport {

    /**
     * Prefix of the details git-utils uses when the remote rejects a ref update
     * (any {@code RemoteRefUpdate} status other than OK / UP_TO_DATE).
     */
    private static final String REMOTE_REJECTED_PREFIX = "Remote rejected update for";

    private GitPushSupport() {
    }

    static void pushBranch(GitOperation gitOperation, File repository, String branchName) {
        try {
            gitOperation.pushBranch(repository, branchName);
        } catch (GitOperationException e) {
            if (isRemoteRejection(e)) {
                throw new ResourceConflictException("Push of branch '" + branchName + "' was rejected by the remote "
                        + "(e.g. non-fast-forward: the branch was updated in the meantime). " + e.getDetails(), e);
            }
            throw e;
        }
    }

    static void pushTag(GitOperation gitOperation, File repository, String tagName) {
        try {
            gitOperation.pushTag(repository, tagName);
        } catch (GitOperationException e) {
            if (isRemoteRejection(e)) {
                throw new ResourceConflictException("Push of tag '" + tagName + "' was rejected by the remote "
                        + "(e.g. the tag already exists). " + e.getDetails(), e);
            }
            throw e;
        }
    }

    private static boolean isRemoteRejection(GitOperationException e) {
        return e.hasOperationContext() && e.getDetails() != null && e.getDetails().startsWith(REMOTE_REJECTED_PREFIX);
    }
}
