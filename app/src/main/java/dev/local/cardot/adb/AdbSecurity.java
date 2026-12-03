package dev.local.cardot.adb;

import android.content.Context;
import android.os.UserManager;

import java.io.DataInputStream;
import java.io.IOException;
import java.net.ConnectException;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Checks device policy and verifies that a fresh ADB endpoint is actually listening. */
final class AdbSecurity {
    static final int PORT = 5555;
    private static final int CONNECT = 0x4e584e43;
    private static final int AUTH = 0x48545541;

    private enum Reply { CLOSED, AUTH_CHALLENGE, CONNECTED, OTHER }

    static final class Refused extends Exception {
        Refused(String reason) { super(reason); }
    }

    private final RemoteAdb.Device device;
    private final String address;
    final boolean alreadyListening;
    private final boolean authenticated;

    private AdbSecurity(RemoteAdb.Device device, String address,
                        boolean alreadyListening, boolean authenticated) {
        this.device = device;
        this.address = address;
        this.alreadyListening = alreadyListening;
        this.authenticated = authenticated;
    }

    static AdbSecurity inspect(Context context, RemoteAdb.Device device, boolean allowUnauthenticated)
            throws IOException, InterruptedException, Refused {
        UserManager users = (UserManager) context.getSystemService(Context.USER_SERVICE);
        if (users != null && users.hasUserRestriction(UserManager.DISALLOW_DEBUGGING_FEATURES)) {
            throw new Refused("设备管理策略已禁用调试。");
        }
        String secure = device.read("ro.adb.secure");
        if ("0".equals(secure) && !allowUnauthenticated) {
            throw new Refused("固件已关闭 ADB 电脑密钥认证。若确认只在可信网络使用，请先勾选「允许无密钥认证」。");
        }
        if (!"0".equals(secure) && !"1".equals(secure)) {
            throw new Refused("无法确认 ADB 电脑密钥认证配置（ro.adb.secure=" + secure + "）。");
        }
        boolean authenticated = "1".equals(secure);

        String address = device.address();
        Reply reply = probe(device, address);
        if (reply == Reply.OTHER) throw new Refused("5555 已被占用，未收到 ADB 响应。");
        return new AdbSecurity(device, address, reply != Reply.CLOSED, authenticated);
    }

    boolean awaitChallenge() throws IOException, InterruptedException {
        for (int attempt = 0; attempt < 10; attempt++) {
            device.waitForListener();
            Reply reply = probe(device, address);
            if (reply != Reply.CLOSED)
                return authenticated ? reply == Reply.AUTH_CHALLENGE : reply != Reply.OTHER;
        }
        return false;
    }

    String confirmedMessage() {
        String head;
        if (authenticated) head = "ADB 已响应密钥认证";
        else head = "ADB 已开启（无密钥认证，同网段设备可直接连接）";
        if ("127.0.0.1".equals(address))
            return head + "，但尚无可显示的局域网 IPv4 地址。";
        return head + "\nadb connect " + address + ":" + PORT;
    }

    static String portState(RemoteAdb.Device device) {
        try {
            Reply reply = probe(device, device.address());
            if (reply == Reply.AUTH_CHALLENGE) return "响应密钥认证";
            if (reply == Reply.CONNECTED) return "响应 ADB 连接（无密钥认证）";
            if (reply == Reply.CLOSED) return "未监听";
            return "端口有响应，但不是 ADB";
        } catch (IOException e) {
            return "探测失败：" + e.getMessage();
        }
    }

    private static Reply probe(RemoteAdb.Device device, String address) throws IOException {
        Socket connected;
        try {
            connected = device.connectToAdb(address);
        } catch (ConnectException refused) {
            return Reply.CLOSED;
        }
        try (Socket socket = connected) {
            try {
                byte[] banner = "host::\0".getBytes("US-ASCII");
                ByteBuffer hello = ByteBuffer.allocate(24 + banner.length).order(ByteOrder.LITTLE_ENDIAN);
                hello.putInt(CONNECT).putInt(0x01000000).putInt(4096).putInt(banner.length);
                hello.putInt(checksum(banner)).putInt(~CONNECT).put(banner);
                socket.getOutputStream().write(hello.array());

                DataInputStream input = new DataInputStream(socket.getInputStream());
                byte[] bytes = new byte[24];
                input.readFully(bytes);
                ByteBuffer header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
                int command = header.getInt(0);
                if (header.getInt(20) != ~command) return Reply.OTHER;
                if (command == AUTH && header.getInt(4) == 1 && header.getInt(8) == 0
                        && header.getInt(12) == 20) {
                    byte[] token = new byte[20];
                    input.readFully(token);
                    return header.getInt(16) == checksum(token) ? Reply.AUTH_CHALLENGE : Reply.OTHER;
                }
                if (command == CONNECT) return Reply.CONNECTED;
                return Reply.OTHER;
            } catch (IOException incomplete) {
                return Reply.OTHER;
            }
        }
    }

    private static int checksum(byte[] bytes) {
        int result = 0;
        for (byte b : bytes) result += b & 255;
        return result;
    }
}
