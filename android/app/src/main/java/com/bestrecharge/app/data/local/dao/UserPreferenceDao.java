package com.bestrecharge.app.data.local.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.bestrecharge.app.data.local.entities.UserPreferenceEntity;

import java.util.List;

@Dao
public interface UserPreferenceDao {
    @Query("SELECT value FROM user_preferences WHERE key = :key LIMIT 1")
    String getPreference(String key);

    @Query("SELECT * FROM user_preferences")
    List<UserPreferenceEntity> getAllPreferences();

    @Query("SELECT * FROM user_preferences")
    LiveData<List<UserPreferenceEntity>> getAllPreferencesLiveData();

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void setPreference(UserPreferenceEntity preference);

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void setPreferences(List<UserPreferenceEntity> preferences);

    @Query("DELETE FROM user_preferences")
    void deleteAll();
}
