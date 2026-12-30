package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;
import androidx.room.Update;
import com.hpp.accountantpro.data.entities.User;
import java.util.List;

@Dao
public interface UserDao {
    @Query("SELECT * FROM users WHERE member_company=:company AND member_request IS NOT NULL AND member_error IS NULL AND is_super_admin=0 AND is_deleted=0")
    List<User> pendingMembers(String company);

    @Query("SELECT EXISTS(SELECT 1 FROM users WHERE member_request IS NOT NULL AND is_deleted=0)")
    boolean hasPendingMembers();

    @Query("UPDATE users SET member_request=NULL,member_company=NULL,member_bells=NULL,member_error=NULL,is_synced=1,employee_code=:code WHERE id=:id AND member_request=:request")
    int confirmMember(String id,String request,String code);

    @Query("UPDATE users SET member_error=:error WHERE id=:id AND member_request=:request")
    void rejectMember(String id,String request,String error);

    @androidx.room.Transaction
    default void mergeMember(User remote){
        User local=getUserByIdSync(remote.id);
        if(local==null)insert(remote);
        else if(local.memberRequest==null)update(remote);
    }

    @Query("SELECT EXISTS(SELECT 1 FROM users WHERE is_deleted=0 AND is_super_admin=0 " +
            "AND COALESCE(role_code,'') NOT IN ('OWNER','GUEST') AND id<>:owner)")
    LiveData<Boolean> hasStaff(String owner);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void insert(User user);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(User user);

    @Update
    void update(User user);

    @Query("SELECT count(*) FROM users WHERE is_deleted = 0")
    int getCount();

    @Query("SELECT * FROM users WHERE is_deleted = 0 ORDER BY is_super_admin DESC, full_name ASC")
    LiveData<List<User>> getAllUsers();

    @Query("SELECT * FROM users WHERE is_deleted = 0 ORDER BY is_super_admin DESC, full_name ASC")
    List<User> getAllActiveUsersSync();

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    User getUserByIdSync(String id);

    @Query("SELECT COUNT(*) FROM users WHERE is_deleted = 0 AND LOWER(username) = LOWER(:username) AND id != :excludeId")
    int countByUsername(String username, String excludeId);

    @Query("SELECT COUNT(*) FROM users WHERE is_deleted = 0 AND LOWER(email) = LOWER(:email) AND id != :excludeId")
    int countByEmailExcluding(String email, String excludeId);

    @Query("SELECT COUNT(*) FROM users WHERE is_deleted = 0 AND phone = :phone AND id != :excludeId")
    int countByPhoneExcluding(String phone, String excludeId);

    @Query("SELECT COUNT(*) FROM users WHERE is_deleted = 0 AND UPPER(employee_code) = UPPER(:code) AND id != :excludeId")
    int countByEmployeeCodeExcludingId(String code, String excludeId);

    @Query("SELECT COUNT(*) FROM users WHERE is_deleted = 0 AND UPPER(employee_code) = UPPER(:code)")
    int countByEmployeeCode(String code);

    @Query("SELECT * FROM users WHERE is_deleted = 0 AND member_request IS NULL AND (LOWER(email) = LOWER(:identifier) OR phone = :identifier OR LOWER(username) = LOWER(:identifier)) AND password_hash = :passwordHash LIMIT 1")
    LiveData<User> login(String identifier, String passwordHash);

    @Query("SELECT * FROM users WHERE is_deleted = 0 AND member_request IS NULL AND (LOWER(email) = LOWER(:identifier) OR phone = :identifier OR LOWER(username) = LOWER(:identifier)) AND password_hash = :passwordHash LIMIT 1")
    User loginByIdentifierSync(String identifier, String passwordHash);

    @Query("SELECT * FROM users WHERE is_deleted = 0 AND (LOWER(email) = LOWER(:identifier) OR phone = :identifier OR LOWER(username) = LOWER(:identifier)) LIMIT 1")
    User getByEmailOrPhoneSync(String identifier);

    @Query("SELECT * FROM users WHERE is_deleted = 0 AND LOWER(username) = LOWER(:username) LIMIT 1")
    User getByUsernameSync(String username);

    @Query("SELECT * FROM users WHERE is_super_admin = 1 AND is_deleted = 0 ORDER BY CASE WHEN email IS NOT NULL AND email != '' THEN 0 ELSE 1 END, updated_at DESC LIMIT 1")
    User getFirstSuperAdminSync();

    @Query("SELECT * FROM users WHERE is_super_admin = 1 AND is_deleted = 0 ORDER BY CASE WHEN email IS NOT NULL AND email != '' THEN 0 ELSE 1 END, updated_at DESC")
    List<User> getAllSuperAdminsSync();

    @Query("UPDATE users SET is_active = :active, updated_at = :updatedAt WHERE id = :userId")
    void setUserActiveSync(String userId, boolean active, long updatedAt);

    @Query("UPDATE users SET password_hash = :hash, updated_at = :updatedAt WHERE id = :userId")
    void updatePasswordHashSync(String userId, String hash, long updatedAt);

    @Query("UPDATE users SET max_devices = :maxDevices, updated_at = :updatedAt WHERE id = :userId")
    void updateMaxDevicesSync(String userId, int maxDevices, long updatedAt);

    @Query("UPDATE users SET is_deleted = 1, is_active = 0, updated_at = :updatedAt WHERE id = :userId")
    void softDeleteUserSync(String userId, long updatedAt);

    // ===== Phase 4: active staff count per role (offline source of truth) =====
    @Query("SELECT COUNT(*) FROM users WHERE role_code = :role AND is_active = 1 AND is_deleted = 0 AND is_super_admin = 0")
    int countActiveStaffByRoleSync(String role);
}
