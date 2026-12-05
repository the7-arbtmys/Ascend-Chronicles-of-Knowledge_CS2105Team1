
package Frontend.story;

import Frontend.utils.FontManager;
import Frontend.utils.GameButton;

import javax.swing.*;
import javax.swing.text.BadLocationException;
import javax.swing.text.DefaultCaret;
import java.awt.*;
import java.awt.event.HierarchyEvent;
import java.awt.geom.Area;
import java.awt.geom.Rectangle2D;

public final class OpeningStoryPanel extends JPanel {
    private static final Color PAPER = new Color(248, 239, 213);
    private static final Color INK = new Color(57, 43, 55);

    private static final String[][] LINES = {
            {
                    "Narrator: Beyond the boundaries of the known universe existed a being unlike any other."
            },
            {
                    "Narrator: A mind capable of understanding the very foundations of reality."
            },
            {
                    "Narrator: To this being, the universe was an open book."
            },
            {
                    "Narrator: …But such knowledge did not go unnoticed.",
                    "Cosmic Arbiter: No single being should hold the knowledge to reshape existence."
            },
            {
                    "Narrator: Feeling what this knowledge could bring, the Cosmic Arbiter divided the being’s memories into three fragments."
            },
            {
                    "Narrator: Each fragment was scattered across a different dimension, entrusted to a guardian.",
                    "Narrator: With their memories shattered, even their identity began to disappear.",
                    "Narrator: And so, their consciousness wandered into a realm between worlds.",
                    "Narrator: Where forgotten memories await."
            },
            {
                    "Remnis: Ah… you’re finally awake.",
                    "Main Character: I remember a voice. Was it yours?"
            },
            {
                    "Remnis: Your memories are gone, and even your name has been lost.",
                    "Remnis: Tell me, what should I call you?"
            }
    };

    private final JLabel speaker = new JLabel(" ");
    private final Dialogue dialogue = new Dialogue();
    private final JButton next = new JButton("Next") {
        @Override
        protected void paintComponent(Graphics graphics) {
            Graphics2D g = (Graphics2D) graphics.create();
            if (getModel().isPressed() && getModel().isArmed()) g.translate(0, 1);
            if (!isEnabled()) g.setComposite(AlphaComposite.SrcOver.derive(0.65f));
            if (!(getUI() instanceof GameButton.FrameUI)) GameButton.paintFrame(g, this);
            super.paintComponent(g);
            g.dispose();
        }
    };
    private final StoryEffectsConfig effects = StoryEffectsConfig.load();
    private final StorySceneEffects scene = new StorySceneEffects(effects);
    private final StoryTypewriter writer = new StoryTypewriter(effects, dialogue::showCharacters);
    private final Runnable onFinished;
    private int slide;
    private int lineOnSlide;

    // The menu's one-shot typing callback cannot be stopped. The story owns its audio for skippable lines.
    public OpeningStoryPanel(Runnable onFinished, Runnable playTypingSound) {
        super(new BorderLayout());
        this.onFinished = onFinished;
        setBackground(PAPER);
        setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createEmptyBorder(12, 16, 12, 16),
                BorderFactory.createCompoundBorder(
                        BorderFactory.createLineBorder(INK, 3),
                        BorderFactory.createEmptyBorder(7, 7, 7, 7))));
        add(scene, BorderLayout.CENTER);

        speaker.setFont(FontManager.bold(24f));
        speaker.setForeground(new Color(91, 59, 103));
        JPanel dialogueBox = new JPanel(new BorderLayout(0, 4)) {
            @Override
            protected void paintComponent(Graphics g) {
                StorySceneEffects.paintParchment(g, getWidth(), getHeight());
            }
        };
        dialogueBox.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(139, 107, 73), 2),
                BorderFactory.createEmptyBorder(6, 14, 6, 14)));
        dialogueBox.add(speaker, BorderLayout.NORTH);
        dialogueBox.add(dialogue, BorderLayout.CENTER);

        next.setFont(FontManager.bold(next.getFont().getSize2D()));
        next.setForeground(new Color(31, 33, 29));
        next.setContentAreaFilled(false);
        next.setOpaque(false);
        next.setBorderPainted(false);
        next.setToolTipText("Reveal the current line, then advance the story");
        next.addActionListener(event -> advance());

        JPanel footer = new JPanel(new BorderLayout(18, 0));
        footer.setBackground(PAPER);
        footer.setBorder(BorderFactory.createEmptyBorder(16, 24, 16, 24));
        footer.add(dialogueBox, BorderLayout.CENTER);
        footer.add(next, BorderLayout.EAST);
        add(footer, BorderLayout.SOUTH);

        addHierarchyListener(event -> {
            if ((event.getChangeFlags() & HierarchyEvent.SHOWING_CHANGED) != 0) {
                if (isShowing()) reset();
                else stop();
            }
        });
    }

    private void advance() {
        if (writer.reveal()) return;
        writer.cancel();
        if (lineOnSlide + 1 < LINES[slide].length) {
            lineOnSlide++;
            beginLine();
        } else if (slide + 1 < LINES.length) {
            slide++;
            lineOnSlide = 0;
            next.setEnabled(false);
            scene.showPage(slide, this::beginLine);
        } else {
            next.setEnabled(false);
            stop();
            onFinished.run();
        }
    }

    private void stop() {
        writer.close();
        scene.stop();
    }

    public void reset() {
        stop();
        slide = lineOnSlide = 0;
        next.setText("Next");
        next.setEnabled(false);
        speaker.setText(" ");
        dialogue.setLine("");
        if (isShowing()) {
            writer.open();
            scene.prepare(() -> {
                if (isShowing()) scene.showPage(slide, this::beginLine);
            });
        }
    }

    public void focusNext() {
        next.requestFocusInWindow();
    }

    private void beginLine() {
        String line = LINES[slide][lineOnSlide];
        int separator = line.indexOf(": ");
        String name = line.substring(0, separator);
        String words = line.substring(separator + 2);
        speaker.setText(name);
        dialogue.setLine(words);
        next.setText(slide >= 6 ? "Continue" : "Next");
        if (!next.isEnabled()) {
            next.setEnabled(true);
            focusNext();
        }
        writer.begin(name, words);
    }

    // Lay out the complete line once. A growing paint clip reveals ink without moving words.
    private static final class Dialogue extends JTextArea {
        private final Font base = FontManager.regular(26f);
        private int visible;

        Dialogue() {
            super(3, 30);
            setFont(base);
            setForeground(INK);
            setOpaque(false);
            setEditable(false);
            setLineWrap(true);
            setWrapStyleWord(true);
            ((DefaultCaret) getCaret()).setUpdatePolicy(DefaultCaret.NEVER_UPDATE);
            setPreferredSize(getPreferredSize());
        }

        void setLine(String words) {
            visible = 0;
            setText(words);
            fit();
        }

        void showCharacters(int count) {
            if (visible == count) return;
            visible = count;
            repaint();
        }

        @Override
        public void setBounds(int x, int y, int width, int height) {
            boolean resized = width != getWidth() || height != getHeight();
            super.setBounds(x, y, width, height);
            if (resized) fit();
        }

        private void fit() {
            if (base == null || getWidth() <= 0 || getHeight() <= 0) return;
            setFont(base);
            for (int size = base.getSize(); size > 14; size--) {
                Rectangle2D end = position(getDocument().getLength());
                if (end == null || end.getMaxY() <= getHeight() - getInsets().bottom) break;
                setFont(base.deriveFont((float) size - 1));
            }
        }

        private Rectangle2D position(int offset) {
            try {
                return modelToView2D(offset);
            } catch (BadLocationException error) {
                throw new IllegalStateException(error);
            }
        }

        @Override
        protected void paintComponent(Graphics graphics) {
            if (visible <= 0) return;
            if (visible >= getDocument().getLength()) {
                super.paintComponent(graphics);
                return;
            }
            Rectangle2D end = position(visible);
            if (end == null) return;
            Area shown = new Area(new Rectangle2D.Double(0, 0, getWidth(), end.getY()));
            shown.add(new Area(new Rectangle2D.Double(0, end.getY(), end.getX(), end.getHeight())));
            Graphics2D g = (Graphics2D) graphics.create();
            g.clip(shown);
            super.paintComponent(g);
            g.dispose();
        }
    }
}
