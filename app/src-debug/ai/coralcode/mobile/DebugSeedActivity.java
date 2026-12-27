package ai.coralcode.mobile;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;

import ai.coralcode.mobile.AppModels.CoralSession;
import ai.coralcode.mobile.AppModels.OpenCodeSession;

/**
 * Debug-build-only local test seeder. It is excluded from the release manifest
 * and source set; the release APK has no exported helper or seed entry point.
 */
public class DebugSeedActivity extends Activity {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        CoralCodeApp app = (CoralCodeApp) getApplication();
        String coral = getIntent().getStringExtra("coral_key");
        if (coral != null && !coral.trim().isEmpty()) {
            app.accounts.saveCoral(new CoralSession(coral.trim(), System.currentTimeMillis()));
        }
        String access = getIntent().getStringExtra("oc_access");
        String refresh = getIntent().getStringExtra("oc_refresh");
        String client = getIntent().getStringExtra("oc_client");
        String org = getIntent().getStringExtra("oc_org");
        String orgName = getIntent().getStringExtra("oc_org_name");
        if (access != null && !access.trim().isEmpty() && refresh != null && !refresh.trim().isEmpty()
                && client != null && !client.trim().isEmpty() && org != null && !org.trim().isEmpty()) {
            OpenCodeSession s = new OpenCodeSession();
            s.clientId = client.trim();
            s.accessToken = access.trim();
            s.refreshToken = refresh.trim();
            s.orgId = org.trim();
            s.orgName = orgName == null || orgName.trim().isEmpty() ? s.orgId : orgName.trim();
            long now = System.currentTimeMillis();
            s.expiresAt = now + 7L * 24L * 3600L * 1000L;
            s.refreshAt = now + 24L * 3600L * 1000L;
            s.refreshedAt = now;
            app.accounts.saveOpenCode(s);
        }
        Intent launch = new Intent(this, MainActivity.class);
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(launch);
        finish();
    }
}
