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
}
