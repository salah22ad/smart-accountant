package com.hpp.accountantpro.ui.auth;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.entities.User;

public class AuthViewModel extends AndroidViewModel {
    private final AppRepository repository;

    public AuthViewModel(@NonNull Application application) {
        super(application);
        repository = AppRepository.getInstance(application);
    }

    public LiveData<User> login(String username, String passwordHash) {
        return repository.login(username, passwordHash);
    }
}