package dev.bluehouse.enablevolte;

import android.os.IBinder;
import android.os.ParcelFileDescriptor;

interface IPrivilegedService {
    IBinder getSystemService(String name);
    int getServiceUid();
    String getAllowedSystemProperty(String name);
    boolean setAllowedSystemProperty(String name, String value);
    String getTelephonyDiagnosticSnapshot(String kind);
    String getRegionalModemPatchStatus();
    String installRegionalModemPatch();
    String scheduleRegionalModemPatchRemoval();
    int getWifiEnabledState();
    boolean setWifiEnabled(boolean enabled);
    String getRootVoWifiStatus(int subscriptionId);
    String applyRootVoWifiRepair(int subscriptionId);
    String restoreRootVoWifiRepair(int subscriptionId);
    boolean setImsStatusBarMonitoring(boolean enabled, in int[] subscriptionIds);
    String captureRadioLogs(in ParcelFileDescriptor output, boolean redact, boolean includeModem, long modemSinceMs);
    String getModemLoggingStatus();
    String setModemLogging(boolean enable);
    String cycleAirplaneMode(int offSeconds);
    // simPlmns: comma-separated MCC+MNC of the active SIMs, e.g. "41302,41305".
    String getCapabilityPatchStatus(String simPlmns);
    // mccs: comma-separated country codes to add to the 5G capability profile, e.g. "413".
    String installCapabilityPatch(String mccs, String simPlmns);
    String scheduleCapabilityPatchRemoval(String simPlmns);
}
