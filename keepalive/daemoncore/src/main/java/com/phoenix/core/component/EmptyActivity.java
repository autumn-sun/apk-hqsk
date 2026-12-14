package com.phoenix.core.component;

import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.phoenix.core.BuildConfig;
import com.phoenix.core.utils.ServiceUtils;
import com.phoenix.utils.L;
import com.phoenix.utils.UriHelper;

public class EmptyActivity extends AppCompatActivity {
    @Override
    public void onCreate(@Nullable Bundle bundle0) {
        super.onCreate(bundle0);
        if (BuildConfig.FORCE_LOG) {
            L.d("referrer: " + getReferrer());
        }
        try {
            Intent intent = getIntent();
            Intent targetIntent = intent.getParcelableExtra("targetIntent");
            if (targetIntent != null) {
                if (BuildConfig.FORCE_LOG) {
                    L.d("targetIntent: " + UriHelper.decodeIntentUri(intent));
                }
                targetIntent.setPackage(getPackageName());
                startActivity(targetIntent);
            }
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to startActivity: ", tr);
            }
        } finally {
            ServiceUtils.fireService(this);
            finish();
        }
    }
}
