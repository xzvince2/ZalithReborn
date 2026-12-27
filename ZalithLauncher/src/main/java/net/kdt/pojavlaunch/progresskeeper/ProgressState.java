package net.kdt.pojavlaunch.progresskeeper;

import android.content.Context;

public class ProgressState {
    int progress;
    int resid;
    Object[] varArg;

    public int getProgress() {
        return progress;
    }

    public String getText(Context context) {
        try {
            if (resid != -1) return context.getString(resid, varArg);
            if (varArg != null && varArg.length > 0 && varArg[0] != null) return (String) varArg[0];
        } catch (Exception ignored) {
        }
        return "";
    }
}
