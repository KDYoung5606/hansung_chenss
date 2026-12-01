package chenss.client;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Font;
import java.awt.GridLayout;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.Timer;

// 이벤트 미션 화면: 문제, 남은 시간, 답 입력칸. 답을 맞혔는지는 서버가 판정하므로 여기서는 보내기만 한다
public class EventPanel extends JPanel {

    public interface AnswerListener {
        void onAnswer(String text);
    }

    private final JLabel l_title = new JLabel("이벤트 미션!", SwingConstants.CENTER);
    private final JLabel l_question = new JLabel(" ", SwingConstants.CENTER);
    private final JLabel l_time = new JLabel(" ", SwingConstants.CENTER);
    private final JLabel l_notice = new JLabel(" ", SwingConstants.CENTER);
    private final JTextField t_answer = new JTextField(20);
    private final JButton b_submit = new JButton("제출");
    private Timer timer;
    private int secondsLeft;

    public EventPanel(final AnswerListener listener) {
        super(new BorderLayout());
        l_title.setFont(new Font("Malgun Gothic", Font.BOLD, 24));
        l_question.setFont(new Font("Malgun Gothic", Font.BOLD, 22));
        l_time.setFont(new Font("Malgun Gothic", Font.BOLD, 28));
        l_time.setForeground(new Color(200, 40, 40));
        l_notice.setForeground(new Color(200, 40, 40));

        JPanel top = new JPanel(new GridLayout(3, 1));
        top.add(l_title);
        top.add(l_time);
        top.add(l_notice);
        add(top, BorderLayout.NORTH);
        add(l_question, BorderLayout.CENTER);

        ActionListener submit = new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                String text = t_answer.getText().trim();
                if (!text.isEmpty()) {
                    listener.onAnswer(text);
                }
            }
        };
        t_answer.addActionListener(submit);
        b_submit.addActionListener(submit);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.add(t_answer, BorderLayout.CENTER);
        bottom.add(b_submit, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);
    }

    // 미션을 보여 주고 남은 시간을 세기 시작한다
    public void start(String question, int seconds) {
        stop();
        l_question.setText("<html><div style='text-align:center'>" + escape(question) + "</div></html>");
        l_notice.setText(" ");
        t_answer.setText("");
        secondsLeft = seconds;
        showTime();
        timer = new Timer(1000, new ActionListener() {
            @Override
            public void actionPerformed(ActionEvent e) {
                if (secondsLeft > 0) {
                    secondsLeft--;
                    showTime();
                }
            }
        });
        timer.start();
        t_answer.requestFocusInWindow();
    }

    // 관전자용: 문제만 보여 주고 입력은 막는다
    public void setReadOnly(boolean readOnly) {
        t_answer.setEnabled(!readOnly);
        b_submit.setEnabled(!readOnly);
        if (readOnly) {
            l_notice.setText("선수들이 미션을 풀고 있습니다. (관전 중)");
        }
    }

    public void stop() {
        if (timer != null) {
            timer.stop();
            timer = null;
        }
    }

    // 서버가 오답이라고 알려 줬을 때
    public void showWrong() {
        l_notice.setText("틀렸습니다. 다시 입력하세요.");
        t_answer.selectAll();
        t_answer.requestFocusInWindow();
    }

    private void showTime() {
        l_time.setText("남은 시간 " + secondsLeft + "초");
    }

    private String escape(String text) {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
