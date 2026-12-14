package com.hpp.accountantpro.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Update;
import com.hpp.accountantpro.data.entities.User;
import java.util.List;

@Dao
public interface UserDao {
    @Insert
    void insert(User user);

    @Update
    void update(User user);

    @Query("SELECT count(*) FROM users")
    int getCount();

    @Query("SELECT * FROM users ORDER BY is_super_admin DESC, full_name ASC")
    LiveData<List<User>> getAllUsers();

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    User getUserByIdSync(String id);

    @Query("SELECT COUNT(*) FROM users WHERE username = :username AND id != :excludeId")
    int countByUsername(String username, String excludeId);

    @Query("SELECT * FROM users WHERE username = :username AND password_hash = :passwordHash LIMIT 1")
    LiveData<User> login(String username, String passwordHash);

    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    User getByUsernameSync(String username);

    @Query("SELECT * FROM users WHERE is_super_admin = 1 LIMIT 1")
    User getFirstSuperAdminSync();


    @Query("UPDATE users SET is_active = :active, updated_at = :updatedAt WHERE id = :userId")
    void setUserActiveSync(String userId, boolean active, long updatedAt);

    @Query("UPDATE users SET password_hash = :hash, updated_at = :updatedAt WHERE id = :userId")
    void updatePasswordHashSync(String userId, String hash, long updatedAt);

}
