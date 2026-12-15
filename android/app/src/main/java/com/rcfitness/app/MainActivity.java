package com.rcfitness.app;

import android.os.Bundle;
import androidx.activity.EdgeToEdge;
import com.getcapacitor.BridgeActivity;
import com.rcfitness.app.plugins.WorkoutDatabasePlugin;
import com.rcfitness.app.plugins.WorkoutTrackingPlugin;

public class MainActivity extends BridgeActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        registerPlugin(WorkoutDatabasePlugin.class);
        registerPlugin(WorkoutTrackingPlugin.class);
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);
    }
}
