package com.caro.client.ui;

import com.caro.client.network.LanDiscoveryClient;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.util.List;

/**
 * Màn hình Đăng nhập / Đăng ký + Nhập địa chỉ Server hoặc Quét Server LAN qua UDP Broadcast.
 */
public class LoginFrame extends JFrame {
    private final ClientController controller;

    private final JTextField hostField = new JTextField("localhost", 16);
    private final JTextField portField = new JTextField("5000", 6);
    private final JButton scanLanButton = new JButton("Quét LAN (UDP)");

    private final JTextField usernameField = new JTextField(18);
    private final JPasswordField passwordField = new JPasswordField(18);
    private final JButton loginButton = new JButton("Đăng nhập");
    private final JButton registerButton = new JButton("Đăng ký");
    private final JLabel statusLabel = new JLabel("Nhập thông tin để kết nối tới Server Cờ Caro", SwingConstants.CENTER);

    public LoginFrame(ClientController controller) {
        this.controller = controller;
        setTitle("Cờ Caro Online - Đăng nhập");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setResizable(false);
        initUI();
        pack();
        setLocationRelativeTo(null);
    }

    private void initUI() {
        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(BorderFactory.createEmptyBorder(18, 22, 18, 22));

        JLabel title = new JLabel("CỜ CARO ONLINE (TCP / LAN)", SwingConstants.CENTER);
        title.setFont(new Font("SansSerif", Font.BOLD, 20));
        title.setForeground(new Color(25, 118, 210));
        root.add(title, BorderLayout.NORTH);

        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(6, 6, 6, 6);
        gbc.fill = GridBagConstraints.HORIZONTAL;

        // Hàng 1: Server IP & Port
        gbc.gridx = 0; gbc.gridy = 0; gbc.weightx = 0;
        form.add(new JLabel("Server IP:"), gbc);

        JPanel serverPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));
        serverPanel.add(hostField);
        serverPanel.add(new JLabel("Port:"));
        serverPanel.add(portField);
        serverPanel.add(scanLanButton);
        gbc.gridx = 1; gbc.gridy = 0; gbc.weightx = 1;
        form.add(serverPanel, gbc);

        // Hàng 2: Username
        gbc.gridx = 0; gbc.gridy = 1; gbc.weightx = 0;
        form.add(new JLabel("Tài khoản:"), gbc);
        gbc.gridx = 1; gbc.gridy = 1; gbc.weightx = 1;
        form.add(usernameField, gbc);

        // Hàng 3: Password
        gbc.gridx = 0; gbc.gridy = 2; gbc.weightx = 0;
        form.add(new JLabel("Mật khẩu:"), gbc);
        gbc.gridx = 1; gbc.gridy = 2; gbc.weightx = 1;
        form.add(passwordField, gbc);

        root.add(form, BorderLayout.CENTER);

        // Hàng nút bấm + Status
        JPanel bottom = new JPanel(new BorderLayout(8, 8));
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.CENTER, 12, 4));
        loginButton.setPreferredSize(new Dimension(130, 34));
        registerButton.setPreferredSize(new Dimension(130, 34));
        loginButton.setBackground(new Color(25, 118, 210));
        loginButton.setForeground(Color.WHITE);
        buttons.add(loginButton);
        buttons.add(registerButton);

        statusLabel.setForeground(new Color(90, 90, 90));
        bottom.add(buttons, BorderLayout.NORTH);
        bottom.add(statusLabel, BorderLayout.SOUTH);

        root.add(bottom, BorderLayout.SOUTH);
        setContentPane(root);

        // Sự kiện
        loginButton.addActionListener(e -> doAuth(true));
        registerButton.addActionListener(e -> doAuth(false));
        passwordField.addActionListener(e -> doAuth(true));
        scanLanButton.addActionListener(e -> doScanLan());
    }

    private void doAuth(boolean isLogin) {
        String host = hostField.getText().trim();
        String portStr = portField.getText().trim();
        String username = usernameField.getText().trim();
        String password = new String(passwordField.getPassword());

        if (host.isEmpty()) {
            setStatus("Vui lòng nhập địa chỉ IP của Server.", true);
            return;
        }
        int port;
        try {
            port = Integer.parseInt(portStr);
        } catch (NumberFormatException ex) {
            setStatus("Port phải là một số nguyên hợp lệ (VD: 5000).", true);
            return;
        }
        if (username.isEmpty() || password.isEmpty()) {
            setStatus("Vui lòng nhập đầy đủ tài khoản và mật khẩu.", true);
            return;
        }

        setBusy(true);
        setStatus("Đang kết nối tới " + host + ":" + port + "...", false);
        controller.authenticate(host, port, username, password, isLogin);
    }

    private void doScanLan() {
        scanLanButton.setEnabled(false);
        setStatus("Đang gửi UDP Broadcast quét Server trong mạng LAN...", false);

        new SwingWorker<List<LanDiscoveryClient.DiscoveredServer>, Void>() {
            @Override
            protected List<LanDiscoveryClient.DiscoveredServer> doInBackground() {
                return LanDiscoveryClient.discoverServers(LanDiscoveryClient.DEFAULT_UDP_PORT, 1500);
            }

            @Override
            protected void done() {
                scanLanButton.setEnabled(true);
                try {
                    List<LanDiscoveryClient.DiscoveredServer> servers = get();
                    if (servers.isEmpty()) {
                        setStatus("Không tìm thấy Server nào trong mạng LAN (kiểm tra Firewall UDP 5001).", true);
                    } else if (servers.size() == 1) {
                        LanDiscoveryClient.DiscoveredServer s = servers.get(0);
                        hostField.setText(s.getHost());
                        portField.setText(String.valueOf(s.getPort()));
                        setStatus("Đã tìm thấy: " + s, false);
                    } else {
                        LanDiscoveryClient.DiscoveredServer chosen = (LanDiscoveryClient.DiscoveredServer)
                                JOptionPane.showInputDialog(LoginFrame.this,
                                        "Chọn Server tìm thấy trong mạng LAN:",
                                        "Kết quả quét LAN",
                                        JOptionPane.PLAIN_MESSAGE,
                                        null,
                                        servers.toArray(),
                                        servers.get(0));
                        if (chosen != null) {
                            hostField.setText(chosen.getHost());
                            portField.setText(String.valueOf(chosen.getPort()));
                            setStatus("Đã chọn: " + chosen, false);
                        }
                    }
                } catch (Exception ex) {
                    setStatus("Lỗi quét LAN: " + ex.getMessage(), true);
                }
            }
        }.execute();
    }

    public void setBusy(boolean busy) {
        loginButton.setEnabled(!busy);
        registerButton.setEnabled(!busy);
    }

    public void setStatus(String message, boolean isError) {
        statusLabel.setText(message);
        statusLabel.setForeground(isError ? new Color(198, 40, 40) : new Color(46, 125, 50));
    }
}
