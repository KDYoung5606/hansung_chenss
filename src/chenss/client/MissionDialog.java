// 2271323 김동영
package chenss.client;

import chenss.common.MissionInfo;
import java.awt.BorderLayout;
import java.awt.Font;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.Timer;

// 찬스 미션 창. 양쪽 화면에 동시에 뜨고, 답을 제출하면 입력칸이 바로 비워져 다시 입력할 수 있다.
// 정답 판정과 시간 제한은 서버가 하고, 여기 남은 시간은 보여 주기만 한다
public class MissionDialog extends JDialog {

  public interface AnswerListener {
    void onAnswer(String answer);
  }

  private MissionInfo mission;
  private AnswerListener answerListener;
  private JLabel l_time;
  private JLabel l_feedback;
  private JTextField t_answer;
  private Timer countdown;
  private int remaining;

  public MissionDialog(JFrame owner, MissionInfo mission, AnswerListener answerListener) {
    super(owner, "찬스 미션!", false);
    this.mission = mission;
    this.answerListener = answerListener;
    this.remaining = mission.getSeconds();
    this.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);

    buildGUI();
    startCountdown();

    this.pack();
    this.setSize(360, 220);
    this.setLocationRelativeTo(owner);
    this.setVisible(true);
    t_answer.requestFocusInWindow();
  }

  private void buildGUI() {
    JPanel content = new JPanel(new BorderLayout(0, 10));
    content.setBorder(BorderFactory.createEmptyBorder(15, 15, 15, 15));
    content.add(createPromptPanel(), BorderLayout.CENTER);
    content.add(createAnswerPanel(), BorderLayout.SOUTH);
    add(content);
  }

  private JPanel createPromptPanel() {
    JPanel panel = new JPanel(new BorderLayout());

    l_time = new JLabel("", SwingConstants.CENTER);
    updateTimeLabel();

    JLabel l_prompt = new JLabel(mission.getPrompt(), SwingConstants.CENTER);
    l_prompt.setFont(new Font("Malgun Gothic", Font.BOLD, 28));
    l_feedback = new JLabel(" ", SwingConstants.CENTER);
    l_feedback.setForeground(java.awt.Color.RED);

    panel.add(l_time, BorderLayout.NORTH);
    panel.add(l_prompt, BorderLayout.CENTER);
    panel.add(l_feedback, BorderLayout.SOUTH);
    return panel;
  }

  private JPanel createAnswerPanel() {
    JPanel panel = new JPanel(new BorderLayout());

    t_answer = new JTextField();
    t_answer.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        submit();
      }
    });

    JButton b_submit = new JButton("제출");
    b_submit.addActionListener(new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        submit();
      }
    });

    panel.add(t_answer, BorderLayout.CENTER);
    panel.add(b_submit, BorderLayout.EAST);
    return panel;
  }

  // 답을 보내고 입력칸을 바로 비운다 (맞았는지는 서버의 결과 메시지로 알게 된다)
  private void submit() {
    String answer = t_answer.getText().trim();
    t_answer.setText("");
    l_feedback.setText(" ");
    if (!answer.isEmpty()) {
      answerListener.onAnswer(answer);
    }
  }

  private void startCountdown() {
    countdown = new Timer(1000, new ActionListener() {
      @Override
      public void actionPerformed(ActionEvent e) {
        if (remaining > 0) {
          remaining--;
          updateTimeLabel();
        }
      }
    });
    countdown.start();
  }

  private void updateTimeLabel() {
    l_time.setText("남은 시간 : " + remaining + "초");
  }

  // 서버가 오답이라고 알려 왔을 때
  public void showWrong() {
    l_feedback.setText("오답입니다. 다시 입력하세요.");
  }

  public void close() {
    countdown.stop();
    dispose();
  }
}
