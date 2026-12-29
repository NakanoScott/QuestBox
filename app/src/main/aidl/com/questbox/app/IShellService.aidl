package com.questbox.app;

import android.os.Bundle;

interface IShellService {
    void destroy() = 16777114;
    Bundle exec(in String[] command) = 1;
    Bundle inspectSavedWifiNetworks() = 2;
    Bundle repairWifiAutoConnect(in int[] networkIds) = 3;
    Bundle inspectOtaUpdateBlockStatus() = 4;
    Bundle setOtaUpdateBlocked(boolean block) = 5;
}
