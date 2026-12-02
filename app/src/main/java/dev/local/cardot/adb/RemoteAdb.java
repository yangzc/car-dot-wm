package dev.local.cardot.adb;

import android.content.Context;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.util.Collections;

public final class RemoteAdb {
    private static final String PORT_PROPERTY = "service.adb.tcp.port";

    public static synchronized String enable(Context context) {
        try {
            return enable(context, new Device());
        } catch (AdbSecurity.Refused e) {
            return e.getMessage();
        } catch (IOException e) {
            return "开启请求未完成：" + e.getMessage();
        } catch (SecurityException e) {
            return "系统拒绝了应用的开启请求。";
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return "开启请求已中断。";
        }
    }

    static String enable(Context context, Device device)
            throws IOException, InterruptedException, AdbSecurity.Refused {
        AdbSecurity endpoint = AdbSecurity.inspect(context, device);
        if (endpoint.alreadyListening) return endpoint.confirmedMessage();

        String service = device.read("init.svc.adbd");
        if (!"stopped".equals(service) && !"running".equals(service)) {
            return "ADB 服务状态" + (service.isEmpty() ? "未知。" : "为 " + service + "，请稍后再试。");
        }
        String previousPort = device.read(PORT_PROPERTY);
        String targetPort = Integer.toString(AdbSecurity.PORT);
        boolean changePort = !targetPort.equals(previousPort);
        boolean verified = false;
        try {
            if (changePort) {
                device.write(PORT_PROPERTY, targetPort);
                if (!targetPort.equals(device.read(PORT_PROPERTY))) {
                    return "系统未应用端口设置；应用无法将 ADB 设为 5555。";
                }
            }
            // A running USB-only daemon reads its TCP port on service startup.
            device.write("running".equals(service) ? "ctl.restart" : "ctl.start", "adbd");
            verified = endpoint.awaitChallenge();
            if (verified) return endpoint.confirmedMessage();
            return "已请求开启，5555 未返回 ADB 密钥认证响应。";
        } finally {
            if (!verified && changePort && targetPort.equals(device.read(PORT_PROPERTY))) {
                device.write(PORT_PROPERTY, previousPort);
                if (!previousPort.equals(device.read(PORT_PROPERTY))) {
                    throw new IOException("未能恢复原来的 TCP 端口配置");
                }
            }
        }
    }

    static class Device {
        String read(String property) throws IOException, InterruptedException {
            return command("/system/bin/getprop", property);
        }

        void write(String property, String value) throws IOException, InterruptedException {
            command("/system/bin/setprop", property, value);
        }

        private String command(String... args) throws IOException, InterruptedException {
            Process process = new ProcessBuilder(args).redirectErrorStream(true).start();
            try (BufferedReader output = new BufferedReader(new InputStreamReader(process.getInputStream(), "UTF-8"))) {
                StringBuilder result = new StringBuilder();
                String line;
                while ((line = output.readLine()) != null) result.append(line).append(' ');
                String text = result.toString().trim();
                if (process.waitFor() != 0) {
                    throw new IOException(text.isEmpty() ? "系统拒绝操作 " + args[1] : text);
                }
                return text;
            } finally {
                process.destroy();
            }
        }

        String address() throws IOException {
            String fallback = "127.0.0.1";
            for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!network.isUp() || network.isLoopback()) continue;
                for (InetAddress address : Collections.list(network.getInetAddresses())) {
                    if (!(address instanceof Inet4Address) || address.isLoopbackAddress()) continue;
                    if (network.getName().startsWith("wlan")) return address.getHostAddress();
                    if (network.getName().startsWith("eth")) fallback = address.getHostAddress();
                }
            }
            return fallback;
        }

        void waitForListener() throws InterruptedException { Thread.sleep(350); }

        Socket connectToAdb(String address) throws IOException {
            Socket socket = new Socket();
            try {
                socket.connect(new InetSocketAddress(address, AdbSecurity.PORT), 700);
                socket.setSoTimeout(1000);
                return socket;
            } catch (IOException | RuntimeException e) {
                socket.close();
                throw e;
            }
        }
    }
}
