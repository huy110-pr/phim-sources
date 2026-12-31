package com.example.mediacatalog.service;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import android.util.Log;

import androidx.core.app.NotificationCompat;
import androidx.core.app.ServiceCompat;

import com.example.mediacatalog.ui.MainActivity;
import com.example.mediacatalog.util.AdFilterUtil;

import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class DnsVpnService extends VpnService implements Runnable {

    private static final String TAG = "DnsVpnService";
    private static final String CHANNEL_ID = "VpnChannel";
    private static final int NOTIFICATION_ID = 3;

    public static final String ACTION_STOP = "com.example.mediacatalog.STOP_VPN";
    public static final String ACTION_RESTART = "com.example.mediacatalog.RESTART_VPN";
    public static final String ACTION_STATE_CHANGED = "com.example.mediacatalog.VPN_STATE_CHANGED";
    public static final String EXTRA_RUNNING = "extra_running";
    public static final String PREFS_SETTINGS = "app_settings";
    public static final String KEY_VPN_ENABLED = "vpn_enabled";
    public static final String KEY_DNS_PROVIDER = "dns_provider";
    public static final String DNS_PROVIDER_CLOUDFLARE = "cloudflare";
    public static final String DNS_PROVIDER_ADGUARD = "adguard";

    private static final String VPN_ADDRESS = "10.111.222.1";
    private static final String CLOUDFLARE_PRIMARY = "1.1.1.1";
    private static final String CLOUDFLARE_SECONDARY = "1.0.0.1";
    private static final String ADGUARD_PRIMARY = "94.140.14.14";
    private static final String ADGUARD_SECONDARY = "94.140.15.15";
    private static final int DNS_POOL_SIZE = 8;

    private volatile String activeDnsPrimary = CLOUDFLARE_PRIMARY;
    private volatile String activeDnsSecondary = CLOUDFLARE_SECONDARY;
    private volatile String activeDnsLabel = "DNS 1.1.1.1";

    private static volatile boolean running = false;

    private ParcelFileDescriptor vpnInterface = null;
    private Thread vpnThread;
    private ExecutorService dnsExecutor;
    private final Object writeLock = new Object();
    private volatile boolean isLoopRunning = false;

    public static boolean isRunning() {
        return running;
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopVpn(true);
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
            stopSelf();
            return START_NOT_STICKY;
        }

        if (intent != null && ACTION_RESTART.equals(intent.getAction())) {
            // Không phát trạng thái tắt tạm thời khi chỉ khởi động lại để đổi DNS
            stopVpn(false);
        } else if (isLoopRunning) {
            Log.d(TAG, "VPN đã đang chạy");
            return START_STICKY;
        }

        loadSelectedDns();
        Log.d(TAG, "Bắt đầu VPN service (" + activeDnsLabel + ")");
        createNotificationChannel();
        int fgType = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE
                ? ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                : 0;
        ServiceCompat.startForeground(this, NOTIFICATION_ID, createNotification(), fgType);

        isLoopRunning = true;
        setVpnState(true);
        dnsExecutor = Executors.newFixedThreadPool(DNS_POOL_SIZE);
        vpnThread = new Thread(this, "DnsVpnThread");
        vpnThread.start();

        return START_STICKY;
    }

    @Override
    public void run() {
        try {
            Builder builder = new Builder();
            builder.setSession("MediaCatalog DNS");
            builder.addAddress(VPN_ADDRESS, 32);
            builder.addDnsServer(activeDnsPrimary);
            builder.addDnsServer(activeDnsSecondary);
            builder.addRoute(activeDnsPrimary, 32);
            builder.addRoute(activeDnsSecondary, 32);
            builder.allowFamily(OsConstants.AF_INET6);

            vpnInterface = builder.establish();
            if (vpnInterface == null) {
                Log.e(TAG, "Không thể tạo VPN interface");
                stopSelf();
                return;
            }

            Log.i(TAG, "VPN đã kết nối. " + activeDnsLabel);

            FileInputStream in = new FileInputStream(vpnInterface.getFileDescriptor());
            FileOutputStream out = new FileOutputStream(vpnInterface.getFileDescriptor());

            byte[] buffer = new byte[32767];
            StructPollfd pollFd = new StructPollfd();
            pollFd.fd = vpnInterface.getFileDescriptor();
            pollFd.events = (short) OsConstants.POLLIN;
            StructPollfd[] pollFds = {pollFd};

            while (isLoopRunning && !Thread.currentThread().isInterrupted()) {
                try {
                    if (Os.poll(pollFds, 500) <= 0 || !isLoopRunning) continue;
                    int length = in.read(buffer);
                    if (length <= 0) continue;

                    // Copy gói tin trước khi chuyển sang thread pool xử lý song song
                    byte[] packetCopy = new byte[length];
                    System.arraycopy(buffer, 0, packetCopy, 0, length);

                    ExecutorService executor = dnsExecutor;
                    if (executor != null && !executor.isShutdown()) {
                        executor.execute(() -> handlePacket(packetCopy, length, out));
                    }
                } catch (Exception e) {
                    if (isLoopRunning) {
                        Log.e(TAG, "Lỗi đọc gói tin: " + e.getMessage());
                    }
                    break;
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Lỗi VPN: " + e.getMessage(), e);
        } finally {
            if (isLoopRunning) {
                cleanup(true);
            }
        }
    }

    private void handlePacket(byte[] packet, int length, FileOutputStream out) {
        try {
            // Chỉ xử lý IPv4 / UDP / port 53
            int version = (packet[0] >> 4) & 0x0F;
            if (version != 4) return;

            int ipHeaderLen = (packet[0] & 0x0F) * 4;
            if (ipHeaderLen < 20 || ipHeaderLen > length) return;

            int protocol = packet[9] & 0xFF;
            if (protocol != 17) return;

            int udpStart = ipHeaderLen;
            if (udpStart + 8 > length) return;

            int dstPort = ((packet[udpStart + 2] & 0xFF) << 8) | (packet[udpStart + 3] & 0xFF);
            if (dstPort != 53) return;

            int dnsStart = udpStart + 8;
            int dnsLen = length - dnsStart;
            if (dnsLen < 12) return;

            byte[] dnsQuery = new byte[dnsLen];
            System.arraycopy(packet, dnsStart, dnsQuery, 0, dnsLen);

            String domain = extractQueryDomain(dnsQuery);
            byte[] dnsResponse;
            if (domain != null && AdFilterUtil.isBlockedHost(domain)) {
                Log.d(TAG, "Đã chặn DNS quảng cáo: " + domain);
                dnsResponse = buildNxDomainResponse(dnsQuery);
            } else {
                dnsResponse = queryDns(dnsQuery);
            }

            if (dnsResponse == null) return;

            byte[] responsePacket = buildResponse(packet, ipHeaderLen, udpStart, dnsResponse);
            if (responsePacket != null && isLoopRunning) {
                synchronized (writeLock) {
                    out.write(responsePacket);
                }
            }
        } catch (Exception e) {
            if (isLoopRunning) {
                Log.w(TAG, "handlePacket error: " + e.getMessage());
            }
        }
    }

    /** Trích xuất tên miền đầu tiên (QNAME) từ DNS query packet (RFC 1035). */
    private String extractQueryDomain(byte[] dns) {
        if (dns.length < 13) return null;
        int qdCount = ((dns[4] & 0xFF) << 8) | (dns[5] & 0xFF);
        if (qdCount < 1) return null;

        int pos = 12;
        StringBuilder sb = new StringBuilder();
        while (pos < dns.length) {
            int labelLen = dns[pos] & 0xFF;
            if (labelLen == 0) {
                return sb.length() > 0 ? sb.toString() : null;
            }
            // Không hỗ trợ nén con trỏ trong QNAME query để tránh vòng lặp
            if ((labelLen & 0xC0) != 0) return null;
            pos++;
            if (pos + labelLen > dns.length) return null;
            if (sb.length() > 0) sb.append('.');
            for (int i = 0; i < labelLen; i++) {
                sb.append((char) (dns[pos + i] & 0xFF));
            }
            pos += labelLen;
        }
        return null;
    }

    /** Tạo DNS response NXDOMAIN (RCODE=3) trả về ngay cho các domain bị chặn. */
    private byte[] buildNxDomainResponse(byte[] query) {
        byte[] response = query.clone();
        // QR = 1 (response), giữ nguyên OPCODE/RD
        response[2] = (byte) ((query[2] & 0x79) | 0x80);
        // RA = 1, RCODE = 3 (NXDOMAIN)
        response[3] = (byte) 0x83;
        // ANCOUNT, NSCOUNT, ARCOUNT = 0
        for (int i = 6; i < 12; i++) {
            response[i] = 0;
        }
        return response;
    }

    private void loadSelectedDns() {
        String provider = getSharedPreferences(PREFS_SETTINGS, MODE_PRIVATE)
                .getString(KEY_DNS_PROVIDER, DNS_PROVIDER_CLOUDFLARE);
        if (DNS_PROVIDER_ADGUARD.equals(provider)) {
            activeDnsPrimary = ADGUARD_PRIMARY;
            activeDnsSecondary = ADGUARD_SECONDARY;
            activeDnsLabel = "AdGuard DNS 94.140.14.14";
        } else {
            activeDnsPrimary = CLOUDFLARE_PRIMARY;
            activeDnsSecondary = CLOUDFLARE_SECONDARY;
            activeDnsLabel = "Cloudflare DNS 1.1.1.1";
        }
    }

    private byte[] queryDns(byte[] query) {
        byte[] response = queryUpstream(query, activeDnsPrimary);
        if (response != null) return response;
        return queryUpstream(query, activeDnsSecondary);
    }

    /** Gửi DNS query đến upstream. QUAN TRỌNG: protect(socket) để tránh vòng lặp VPN. */
    private byte[] queryUpstream(byte[] query, String serverIp) {
        DatagramSocket socket = null;
        try {
            socket = new DatagramSocket();
            if (!protect(socket)) {
                Log.w(TAG, "Không thể protect socket");
            }
            socket.setSoTimeout(4000);

            InetAddress dnsServer = InetAddress.getByName(serverIp);
            DatagramPacket request = new DatagramPacket(query, query.length, dnsServer, 53);
            socket.send(request);

            byte[] buffer = new byte[4096];
            DatagramPacket response = new DatagramPacket(buffer, buffer.length);
            socket.receive(response);

            byte[] result = new byte[response.getLength()];
            System.arraycopy(response.getData(), response.getOffset(), result, 0, response.getLength());
            return result;
        } catch (Exception e) {
            Log.w(TAG, "DNS query to " + serverIp + " failed: " + e.getMessage());
            return null;
        } finally {
            if (socket != null) socket.close();
        }
    }

    private byte[] buildResponse(byte[] original, int ipHeaderLen, int udpStart, byte[] dnsData) {
        try {
            int udpLen = 8 + dnsData.length;
            int totalLen = ipHeaderLen + udpLen;

            byte[] response = new byte[totalLen];
            System.arraycopy(original, 0, response, 0, ipHeaderLen);

            for (int i = 0; i < 4; i++) {
                byte tmp = response[12 + i];
                response[12 + i] = response[16 + i];
                response[16 + i] = tmp;
            }

            response[2] = (byte) ((totalLen >> 8) & 0xFF);
            response[3] = (byte) (totalLen & 0xFF);
            response[8] = 64;
            response[10] = 0;
            response[11] = 0;

            byte p0 = response[udpStart];
            byte p1 = response[udpStart + 1];
            response[udpStart] = response[udpStart + 2];
            response[udpStart + 1] = response[udpStart + 3];
            response[udpStart + 2] = p0;
            response[udpStart + 3] = p1;

            response[udpStart + 4] = (byte) ((udpLen >> 8) & 0xFF);
            response[udpStart + 5] = (byte) (udpLen & 0xFF);
            response[udpStart + 6] = 0;
            response[udpStart + 7] = 0;

            System.arraycopy(dnsData, 0, response, udpStart + 8, dnsData.length);

            int ipChecksum = calcChecksum(response, 0, ipHeaderLen);
            response[10] = (byte) ((ipChecksum >> 8) & 0xFF);
            response[11] = (byte) (ipChecksum & 0xFF);

            return response;
        } catch (Exception e) {
            Log.e(TAG, "buildResponse error: " + e.getMessage());
            return null;
        }
    }

    private int calcChecksum(byte[] data, int offset, int length) {
        long sum = 0;
        for (int i = 0; i < length - 1; i += 2) {
            sum += ((data[offset + i] & 0xFF) << 8) | (data[offset + i + 1] & 0xFF);
        }
        if ((length & 1) == 1) {
            sum += ((data[offset + length - 1] & 0xFF) << 8);
        }
        while ((sum >> 16) > 0) {
            sum = (sum & 0xFFFF) + (sum >> 16);
        }
        return (int) (~sum & 0xFFFF);
    }

    private void stopVpn(boolean notifyState) {
        isLoopRunning = false;
        if (vpnThread != null) {
            vpnThread.interrupt();
            try {
                vpnThread.join(1000);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            vpnThread = null;
        }
        if (dnsExecutor != null) {
            dnsExecutor.shutdownNow();
            dnsExecutor = null;
        }
        cleanup(notifyState);
    }

    private void cleanup(boolean notifyState) {
        isLoopRunning = false;
        try {
            if (vpnInterface != null) {
                vpnInterface.close();
                vpnInterface = null;
            }
        } catch (IOException e) {
            Log.e(TAG, "Cleanup error: " + e.getMessage());
        }
        if (notifyState) {
            setVpnState(false);
        }
    }

    private void setVpnState(boolean active) {
        running = active;
        getSharedPreferences(PREFS_SETTINGS, MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_VPN_ENABLED, active)
                .apply();
        Intent broadcast = new Intent(ACTION_STATE_CHANGED);
        broadcast.setPackage(getPackageName());
        broadcast.putExtra(EXTRA_RUNNING, active);
        sendBroadcast(broadcast);
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "MediaCatalog VPN",
                    NotificationManager.IMPORTANCE_LOW
            );
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private Notification createNotification() {
        Intent intent = new Intent(this, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                this, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle("MediaCatalog VPN")
                .setContentText("Đang chặn quảng cáo • " + activeDnsLabel)
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .build();
    }

    @Override
    public void onRevoke() {
        Log.d(TAG, "VPN bị hệ thống thu hồi");
        stopVpn(true);
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
        stopSelf();
        super.onRevoke();
    }

    @Override
    public void onDestroy() {
        Log.d(TAG, "VPN service destroy");
        stopVpn(true);
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE);
        super.onDestroy();
    }
}
