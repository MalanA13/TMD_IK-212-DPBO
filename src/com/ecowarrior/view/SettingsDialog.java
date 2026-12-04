package com.ecowarrior.view;

import com.ecowarrior.model.GameStateModel;
import com.ecowarrior.presenter.GamePresenter;

import javax.swing.*;
import java.awt.*;
import java.awt.event.*;

/**
 * SettingsDialog — slider volume BGM & SFX, toggle mute.
 * Dibuka dari menu utama maupun saat game berlangsung.
 */
public class SettingsDialog extends JDialog {
    private final GamePresenter  presenter;

    private JSlider  bgmSlider;
    private JSlider  sfxSlider;
    private JCheckBox muteBox;
    private JLabel   bgmVal;
    private JLabel   sfxVal;

    public SettingsDialog(Frame owner, GamePresenter presenter, GameStateModel model) {
        super(owner, "Pengaturan Audio", true);
        this.presenter = presenter;
        setSize(420, 320);
        setLocationRelativeTo(owner);
        setResizable(false);
        getContentPane().setBackground(new Color(0x1D2025));
        buildUI();
        loadCurrentSettings();
    }

    private void buildUI() {
        JPanel root = new JPanel();
        root.setLayout(new BoxLayout(root, BoxLayout.Y_AXIS));
        root.setBackground(new Color(0x13, 0x16, 0x1C));
        root.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(0xDD, 0xA9, 0x46), 2),
            BorderFactory.createEmptyBorder(18, 24, 18, 24)
        ));

        // Title
        JLabel title = new JLabel("PENGATURAN AUDIO", SwingConstants.CENTER);
        title.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 20));
        title.setForeground(new Color(0xF0EADB));
        title.setAlignmentX(Component.CENTER_ALIGNMENT);
        root.add(title);
        root.add(Box.createVerticalStrut(20));

        // BGM slider
        bgmVal = new JLabel("70%"); bgmVal.setForeground(new Color(0xDDA946));
        bgmSlider = buildSlider(70);
        root.add(sliderRow("Volume BGM (Musik Latar)", bgmSlider, bgmVal));
        root.add(Box.createVerticalStrut(12));

        // SFX slider
        sfxVal = new JLabel("80%"); sfxVal.setForeground(new Color(0xDDA946));
        sfxSlider = buildSlider(80);
        root.add(sliderRow("Volume SFX (Efek Suara)", sfxSlider, sfxVal));
        root.add(Box.createVerticalStrut(12));

        // Mute
        muteBox = new JCheckBox("Mute Semua Audio");
        muteBox.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 13));
        muteBox.setForeground(new Color(0xF0EADB));
        muteBox.setBackground(new Color(0x13, 0x16, 0x1C));
        muteBox.setFocusPainted(false);
        muteBox.setAlignmentX(Component.LEFT_ALIGNMENT);
        root.add(muteBox);
        root.add(Box.createVerticalStrut(20));

        // Buttons
        JButton apply  = btn("Terapkan",     new Color(0x884052), new Color(0xDB8A91));
        JButton cancel = btn("Batal",        new Color(0x36576B), new Color(0x64899A));
        JButton reset  = btn("Reset Default",new Color(0x36576B), new Color(0x64899A));

        apply.addActionListener(e  -> { applySettings(); dispose(); });
        cancel.addActionListener(e -> dispose());
        reset.addActionListener(e  -> resetToDefaults());

        JPanel btnRow = new JPanel(new FlowLayout(FlowLayout.CENTER, 10, 0));
        btnRow.setOpaque(false);
        btnRow.add(apply); btnRow.add(cancel); btnRow.add(reset);
        btnRow.setAlignmentX(Component.CENTER_ALIGNMENT);
        root.add(btnRow);

        // Listeners
        bgmSlider.addChangeListener(e -> {
            bgmVal.setText(bgmSlider.getValue() + "%");
            if (!muteBox.isSelected()) presenter.setBGMVolume(bgmSlider.getValue() / 100f);
        });
        sfxSlider.addChangeListener(e -> {
            sfxVal.setText(sfxSlider.getValue() + "%");
            if (!muteBox.isSelected()) presenter.setSFXVolume(sfxSlider.getValue() / 100f);
        });
        muteBox.addActionListener(e -> {
            boolean m = muteBox.isSelected();
            presenter.muteAll(m);
            if (!m) {
                presenter.setBGMVolume(bgmSlider.getValue() / 100f);
                presenter.setSFXVolume(sfxSlider.getValue() / 100f);
            }
        });

        setContentPane(new JScrollPane(root));
        ((JScrollPane) getContentPane()).setBorder(null);
        ((JScrollPane) getContentPane()).getViewport().setBackground(new Color(0x1D2025));
    }

    private JSlider buildSlider(int initial) {
        JSlider s = new JSlider(0, 100, initial);
        s.setMajorTickSpacing(25);
        s.setPaintTicks(true);
        s.setPaintLabels(true);
        s.setBackground(new Color(0x1D2025));
        s.setForeground(Color.WHITE);
        return s;
    }

    private JPanel sliderRow(String label, JSlider slider, JLabel val) {
        JPanel p = new JPanel(new BorderLayout(8, 4));
        p.setOpaque(false);
        JLabel l = new JLabel(label);
        l.setFont(new Font("Segoe UI", Font.BOLD, 13));
        l.setForeground(Color.WHITE);
        p.add(l,      BorderLayout.NORTH);
        p.add(slider, BorderLayout.CENTER);
        val.setFont(new Font("Segoe UI", Font.BOLD, 13));
        p.add(val,    BorderLayout.EAST);
        return p;
    }

    private JButton btn(String text, Color bg, Color hover) {
        JButton b = new JButton(text);
        b.setFont(new Font("Segoe UI", Font.BOLD, 13));
        b.setBackground(bg);
        b.setForeground(Color.WHITE);
        b.setFocusPainted(false);
        b.setBorder(BorderFactory.createEmptyBorder(8, 18, 8, 18));
        b.setCursor(new Cursor(Cursor.HAND_CURSOR));
        b.addMouseListener(new MouseAdapter() {
            public void mouseEntered(MouseEvent e) { b.setBackground(hover); }
            public void mouseExited (MouseEvent e) { b.setBackground(bg);   }
        });
        return b;
    }

    private void loadCurrentSettings() {
        bgmSlider.setValue((int)(presenter.getBGMVolume() * 100));
        sfxSlider.setValue((int)(presenter.getSFXVolume() * 100));
        muteBox.setSelected(presenter.isMuted());
        bgmVal.setText(bgmSlider.getValue() + "%");
        sfxVal.setText(sfxSlider.getValue() + "%");
    }

    private void applySettings() {
        presenter.setBGMVolume(bgmSlider.getValue() / 100f);
        presenter.setSFXVolume(sfxSlider.getValue() / 100f);
        presenter.setMuted(muteBox.isSelected());
    }

    private void resetToDefaults() {
        bgmSlider.setValue(70); bgmVal.setText("70%");
        sfxSlider.setValue(80); sfxVal.setText("80%");
        muteBox.setSelected(false);
        applySettings();
    }
}
