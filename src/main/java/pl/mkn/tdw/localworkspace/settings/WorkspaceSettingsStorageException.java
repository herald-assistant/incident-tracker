package pl.mkn.tdw.localworkspace.settings;

import pl.mkn.tdw.shared.error.UserFacingApplicationException;
import pl.mkn.tdw.shared.error.UserFacingErrorType;

public class WorkspaceSettingsStorageException extends UserFacingApplicationException {

    WorkspaceSettingsStorageException(String message) {
        super("WORKSPACE_SETTINGS_STORAGE_UNAVAILABLE", UserFacingErrorType.SERVICE_UNAVAILABLE, message);
    }
}
