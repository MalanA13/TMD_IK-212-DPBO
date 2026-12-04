package com.ecowarrior.view;

import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.model.entity.Troop;
import com.ecowarrior.presenter.GamePresenter;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;
import java.awt.geom.RoundRectangle2D;

/**
 * Negotiation Modal View - Panel pop-up 'Tuntut Sidang Rakyat' dengan meter ketegangan dan audio palu sidang.
 */
public class NegotiationModalView extends JDialog {
    private final GamePresenter presenter;
    private final GameStateModel gameStateModel;

    private JProgressBar tensionBar;
    private JLabel tensionLabel;
    private JLabel chanceLabel;
    private JLabel statusLabel;
    private JLabel gavelIcon;
    private Timer animationTimer;
    private Timer gavelAnimationTimer;
    private volatile boolean animating;
    private volatile boolean resultDecided;
    private volatile boolean success;

    public NegotiationModalView(Frame owner, GamePresenter presenter, GameStateModel gameStateModel) {
        super(owner, "Tuntut Sidang Rakyat", true);
        this.presenter = presenter;
        this.gameStateModel = gameStateModel;

        setUndecorated(true);
        setSize(600, 450);
        setLocationRelativeTo(owner);
        setLayout(new BorderLayout());
        setBackground(new Color(0x1D2025));
        setShape(new RoundRectangle2D.Double(0, 0, 600, 450, 20, 20));

        initializeComponents();
        layoutComponents();
        setupAnimations();
    }

    private void initializeComponents() {
        // Background panel with rounded corners
        JPanel contentPanel = new JPanel() {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                Graphics2D g2d = (Graphics2D) g;
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

                // Background
                GradientPaint gp = new GradientPaint(
                    0, 0, new Color(0x131519),
                    0, getHeight(), new Color(0x20232A)
                );
                g2d.setPaint(gp);
                g2d.fillRoundRect(0, 0, getWidth(), getHeight(), 20, 20);

                // Border
                g2d.setColor(new Color(0xDDA946));
                g2d.setStroke(new BasicStroke(3));
                g2d.drawRoundRect(1, 1, getWidth() - 3, getHeight() - 3, 18, 18);
            }
        };
        contentPanel.setLayout(new BorderLayout());
        contentPanel.setOpaque(false);
        contentPanel.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

        // Header
        JPanel headerPanel = new JPanel(new BorderLayout());
        headerPanel.setOpaque(false);
        headerPanel.setBorder(BorderFactory.createEmptyBorder(0, 0, 20, 0));

        JLabel titleLabel = new JLabel("TUNTUT SIDANG RAKYAT", SwingConstants.CENTER);
        titleLabel.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 26));
        titleLabel.setForeground(new Color(0xF0EADB));

        JLabel subtitleLabel = new JLabel("Masa Depan di Tangan Delegasi", SwingConstants.CENTER);
        subtitleLabel.setFont(new Font(Font.MONOSPACED, Font.BOLD, 13));
        subtitleLabel.setForeground(new Color(0xDDA946));

        JPanel titlePanel = new JPanel(new BorderLayout());
        titlePanel.setOpaque(false);
        titlePanel.add(titleLabel, BorderLayout.CENTER);
        titlePanel.add(subtitleLabel, BorderLayout.SOUTH);

        headerPanel.add(titlePanel, BorderLayout.CENTER);

        // Close button
        JButton closeButton = new JButton("✕") {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2d = (Graphics2D) g.create();
                g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2d.setColor(getBackground());
                g2d.fillOval(0, 0, getWidth(), getHeight());
                g2d.setColor(getForeground());
                g2d.setStroke(new BasicStroke(2));
                g2d.drawLine(8, 8, getWidth() - 8, getHeight() - 8);
                g2d.drawLine(getWidth() - 8, 8, 8, getHeight() - 8);
                g2d.dispose();
            }
        };
        closeButton.setPreferredSize(new Dimension(32, 32));
        closeButton.setBackground(new Color(0x7B2931));
        closeButton.setForeground(Color.WHITE);
        closeButton.setBorder(BorderFactory.createEmptyBorder(4, 4, 4, 4));
        closeButton.setFocusPainted(false);
        closeButton.setCursor(new Cursor(Cursor.HAND_CURSOR));
        closeButton.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseEntered(MouseEvent e) {
                closeButton.setBackground(new Color(0xE57373));
            }
            @Override
            public void mouseExited(MouseEvent e) {
                closeButton.setBackground(new Color(0x7B2931));
            }
        });
        closeButton.addActionListener(e -> {
            if (!animating && !resultDecided) {
                // Player cancels negotiation - counts as failure
                onNegotiationEnd(false);
            }
        });

        JPanel headerWrapper = new JPanel(new BorderLayout());
        headerWrapper.setOpaque(false);
        headerWrapper.add(headerPanel, BorderLayout.CENTER);
        headerWrapper.add(closeButton, BorderLayout.EAST);

        // Center - Tension Meter
        JPanel centerPanel = new JPanel();
        centerPanel.setLayout(new BoxLayout(centerPanel, BoxLayout.Y_AXIS));
        centerPanel.setOpaque(false);
        centerPanel.setBorder(BorderFactory.createEmptyBorder(20, 40, 20, 40));

        // Tension label
        tensionLabel = new JLabel("TEKANAN ASPIRASI", SwingConstants.CENTER);
        tensionLabel.setFont(new Font("Segoe UI", Font.BOLD, 16));
        tensionLabel.setForeground(new Color(0xDDA946));
        tensionLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        // Tension Bar
        tensionBar = new JProgressBar(0, 100);
        tensionBar.setValue(0);
        tensionBar.setStringPainted(true);
        tensionBar.setString("0%");
        tensionBar.setPreferredSize(new Dimension(400, 30));
        tensionBar.setMaximumSize(new Dimension(400, 30));
        tensionBar.setBackground(new Color(0x20232A));
        tensionBar.setForeground(new Color(0xDDA946));
        tensionBar.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(0xDDA946), 2),
            BorderFactory.createEmptyBorder(2, 2, 2, 2)
        ));
        tensionBar.setAlignmentX(Component.CENTER_ALIGNMENT);

        // Chance label
        chanceLabel = new JLabel("Peluang: 0%", SwingConstants.CENTER);
        chanceLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        chanceLabel.setForeground(new Color(0xDDA946));
        chanceLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        // Gavel icon
        gavelIcon = new JLabel("⚖", SwingConstants.CENTER);
        gavelIcon.setFont(new Font("Segoe UI Emoji", Font.PLAIN, 64));
        gavelIcon.setAlignmentX(Component.CENTER_ALIGNMENT);

        // Status label
        statusLabel = new JLabel("Menunggu keputusan sidang...", SwingConstants.CENTER);
        statusLabel.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        statusLabel.setForeground(new Color(0xCFBDA7));
        statusLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        centerPanel.add(tensionLabel);
        centerPanel.add(Box.createVerticalStrut(10));
        centerPanel.add(tensionBar);
        centerPanel.add(Box.createVerticalStrut(15));
        centerPanel.add(chanceLabel);
        centerPanel.add(Box.createVerticalStrut(20));
        centerPanel.add(gavelIcon);
        centerPanel.add(Box.createVerticalStrut(20));
        centerPanel.add(statusLabel);

        // Footer - info
        JPanel footerPanel = new JPanel();
        footerPanel.setOpaque(false);
        footerPanel.setLayout(new BoxLayout(footerPanel, BoxLayout.Y_AXIS));
        footerPanel.setBorder(BorderFactory.createEmptyBorder(20, 0, 0, 0));

        JLabel infoLabel = new JLabel(
            "<html><center>Peluang keberhasilan: 10% per pion di gerbang (maks 90%)<br>" +
            "Tekan tutup untuk membatalkan negosiasi (dianggap gagal)</center></html>",
            SwingConstants.CENTER);
        infoLabel.setFont(new Font("Segoe UI", Font.PLAIN, 11));
        infoLabel.setForeground(new Color(0x94A3B8));
        infoLabel.setAlignmentX(Component.CENTER_ALIGNMENT);

        footerPanel.add(infoLabel);

        // Assemble
        contentPanel.add(headerWrapper, BorderLayout.NORTH);
        contentPanel.add(centerPanel, BorderLayout.CENTER);
        contentPanel.add(footerPanel, BorderLayout.SOUTH);

        setContentPane(contentPanel);
    }

    private void layoutComponents() {
        // Already done in initializeComponents
    }

    private void setupAnimations() {
        // Tension bar animation
        animationTimer = new Timer(50, e -> {
            if (!animating) {
                animationTimer.stop();
                return;
            }

            int current = tensionBar.getValue();
            int target = tensionBar.getValue() + 2;
            if (target >= tensionBar.getMaximum()) {
                target = tensionBar.getMaximum();
                animationTimer.stop();
                animating = false;
                onAnimationComplete();
            }
            tensionBar.setValue(target);
            tensionBar.setString(target + "%");

            // Update chance label
            int chance = (int) (target * 0.9); // 90% max
            chanceLabel.setText("Peluang: " + Math.min(90, chance) + "%");
        });
        animationTimer.setRepeats(true);

        // Gavel animation
        gavelAnimationTimer = new Timer(200, e -> {
            if (!animating) {
                gavelAnimationTimer.stop();
                return;
            }
            // Shake gavel icon
            int offset = (int) (Math.sin(System.currentTimeMillis() * 0.02) * 5);
            gavelIcon.setLocation(gavelIcon.getX() + offset, gavelIcon.getY());
        });
        gavelAnimationTimer.setRepeats(true);

        // Initial setup
        tensionBar.setValue(0);
        tensionBar.setString("0%");
        chanceLabel.setText("Peluang: 0%");
    }

    public void startNegotiation(int troopsAtGate) {
        animating = true;
        resultDecided = false;

        int pct = gameStateModel != null ? gameStateModel.getBreachedPercentage() : 100;
        int targetVal = Math.max(75, pct);
        tensionBar.setMaximum(targetVal);

        // Start animations
        animationTimer.start();
        gavelAnimationTimer.start();

        com.ecowarrior.audio.SoundManager.getInstance().playSFX("gavel_tap");

        statusLabel.setText("Sidang Istimewa Rakyat Sedang Berlangsung...");
    }

    private void onAnimationComplete() {
        animating = false;
        gavelAnimationTimer.stop();

        // Kemenangan adil: Kuorum penuh menjamin aspirasi rakyat disahkan
        int breached = (gameStateModel != null) ? gameStateModel.getTroopsBreachedCount() : 5;
        int target = (gameStateModel != null) ? gameStateModel.getTargetBreachedCount() : 5;
        double successChance = (breached >= target) ? 1.0 : Math.max(0.75, (double) breached / target);

        success = Math.random() <= successChance;
        resultDecided = true;

        if (success) {
            tensionBar.setForeground(new Color(0x81C784));
            tensionBar.setString("DISETUJUI 100%");
            chanceLabel.setText("Aspirasi Rakyat Diterima: 100% - REFORMASI MENANG!");
            chanceLabel.setForeground(new Color(0x81C784));
            statusLabel.setText("6 Agenda Reformasi Resmi Disahkan! Selamat!");
            statusLabel.setForeground(new Color(0x81C784));

            // Play success gavel sound
            com.ecowarrior.audio.SoundManager.getInstance().playSFX("undian_menang");
        } else {
            tensionBar.setForeground(new Color(0xE57373));
            tensionBar.setString("BUNTU 100%");
            chanceLabel.setText("Peluang: 0% - SIDANG BUNTU");
            chanceLabel.setForeground(new Color(0xE57373));
            statusLabel.setText("Negosiasi Buntu, Massa Mundur Teratur");
            statusLabel.setForeground(new Color(0xE57373));

            // Play fail gavel sound
            com.ecowarrior.audio.SoundManager.getInstance().playSFX("undian_gagal");
        }

        // Disable close button after result
        // Show result for 3 seconds then auto-close
        Timer resultTimer = new Timer(3000, e -> {
            onNegotiationEnd(success);
        });
        resultTimer.setRepeats(false);
        resultTimer.start();
    }

    private int countTroopsAtGate() {
        return (int) gameStateModel.getPlayerTroops().stream()
            .filter(t -> t.isActive() && t.getY() <= GameStateModel.VICTORY_Y + 100)
            .count();
    }

    private void onNegotiationEnd(boolean success) {
        presenter.onNegotiationResult(success);
        dispose();
    }

    @Override
    public void dispose() {
        if (animationTimer != null) animationTimer.stop();
        if (gavelAnimationTimer != null) gavelAnimationTimer.stop();
        super.dispose();
    }
}