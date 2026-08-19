package com.example.nativedisplay;

import android.app.Application;

import com.clevertap.android.sdk.ActivityLifecycleCallback;
import com.clevertap.android.sdk.CleverTapAPI;

public class MyApplication extends Application {
    @Override
    public void onCreate(){
        CleverTapAPI.setDebugLevel(CleverTapAPI.LogLevel.VERBOSE);
        ActivityLifecycleCallback.register(this);
        super.onCreate();

    }
}
