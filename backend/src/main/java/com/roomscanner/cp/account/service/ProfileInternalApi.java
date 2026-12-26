package com.roomscanner.cp.account.service;

import com.roomscanner.cp.account.dto.ProfileData.*;
import java.util.UUID;

public interface ProfileInternalApi {
    Profile get(UUID owner);
    Profile update(UUID owner, Update change);
    Avatar upload(UUID owner, Upload file);
}
