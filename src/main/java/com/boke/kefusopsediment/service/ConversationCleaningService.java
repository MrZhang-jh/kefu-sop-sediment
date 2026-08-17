package com.boke.kefusopsediment.service;

import com.boke.kefusopsediment.domain.RawMessage;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Service
public class ConversationCleaningService {
    public static final String CLEANING_VERSION = "cleaning-v4";
    private static final Set<String> NOISE_TEXTS = Set.of("您好", "你好", "在吗", "谢谢", "好的", "收到", "嗯", "哦", "哈喽");
    private static final List<String> SYSTEM_NOISE = List.of("欢迎咨询", "正在为您转接", "请稍候", "会话已结束", "邀请您评价", "满意度评价", "排队中");
    private static final Pattern HTML = Pattern.compile("<[^>]+>");
    private static final Pattern EMAIL = Pattern.compile("(?i)[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}");
    private static final Pattern PHONE = Pattern.compile("(?<!\\d)1[3-9]\\d{9}(?!\\d)");
    private static final Pattern ID_CARD = Pattern.compile("(?<!\\d)\\d{17}[0-9Xx](?!\\d)|(?<!\\d)\\d{15}(?!\\d)");
    private static final Pattern IP = Pattern.compile("(?<!\\d)(?:\\d{1,3}\\.){3}\\d{1,3}(?!\\d)");
    private static final Pattern SECRET_QUERY = Pattern.compile("(?i)(token|nonce|sign|signature|access_key)=([^&\\s]+)");
    private static final Pattern SPACES = Pattern.compile("[\\t\\x0B\\f\\r ]+");
    private static final Pattern MEANINGFUL = Pattern.compile("[\\p{L}\\p{N}]");
    private static final Pattern STEP_WORDS = Pattern.compile("点击|进入|选择|提供|检查|重新|联系|提交|等待|操作|打开|关闭");
    private static final Pattern RESULT_WORDS = Pattern.compile("可以|完成|解决|恢复|成功|无法|需要|建议|已经|已为|处理完");
    private static final Pattern QUESTION_SIGNAL = Pattern.compile("怎么|如何|为什么|无法|不能|失败|异常|未到账|不到账|没到|退款|投诉|开票|找回|丢失|卡住|报错|扣款|充值|登录|绑定|解绑|申诉|查询");
    private static final Pattern GENERIC_AGENT_REPLY = Pattern.compile("^(好的|收到|知道了|已反馈|已记录|已提交|稍等|请稍等|正在处理|帮您反馈|这边反馈|耐心等待|后续回复)[了哈呢啊呀，。！!～~]*$");

    public List<CleanedSegment> clean(List<RawMessage> messages) {
        List<Turn> turns = mergeTurns(messages);
        List<CleanedSegment> result = new ArrayList<>();
        StringBuilder customer = new StringBuilder();
        StringBuilder agent = new StringBuilder();
        Set<String> sourceMessageIds = new LinkedHashSet<>();
        for (Turn turn : turns) {
            if ("customer".equals(turn.sender())) {
                if (!customer.isEmpty() && !agent.isEmpty()) {
                    result.add(segment(result.size() + 1, customer.toString(), agent.toString(), sourceMessageIds));
                    customer.setLength(0);
                    agent.setLength(0);
                    sourceMessageIds.clear();
                }
                append(customer, turn.content());
            } else if (!customer.isEmpty()) {
                append(agent, turn.content());
            }
            if (!customer.isEmpty()) sourceMessageIds.addAll(turn.sourceMessageIds());
        }
        if (!customer.isEmpty()) result.add(segment(result.size() + 1, customer.toString(), agent.toString(), sourceMessageIds));
        if (result.isEmpty()) {
            result.add(new CleanedSegment(1, "", "", "", 0, "INVALID", "NO_EFFECTIVE_CONTENT",
                    false, CLEANING_VERSION, List.of()));
        }
        return result;
    }

    private List<Turn> mergeTurns(List<RawMessage> messages) {
        List<Turn> turns = new ArrayList<>();
        for (RawMessage message : messages) {
            String sender = normalizeSender(message.getSender());
            if (sender == null) continue;
            String content = sanitize(message.getContent());
            if (isNoise(content)) continue;
            if (!turns.isEmpty() && turns.get(turns.size() - 1).sender().equals(sender)) {
                Turn previous = turns.remove(turns.size() - 1);
                List<String> ids = new ArrayList<>(previous.sourceMessageIds());
                ids.add(message.getSourceMessageId());
                turns.add(new Turn(sender, previous.content() + "\n" + content, ids));
            } else {
                turns.add(new Turn(sender, content, List.of(message.getSourceMessageId())));
            }
        }
        return turns;
    }

    String sanitize(String content) {
        if (content == null) return "";
        String text = HTML.matcher(content).replaceAll(" ")
                .replace("&nbsp;", " ").replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">");
        text = EMAIL.matcher(text).replaceAll("[邮箱]");
        text = PHONE.matcher(text).replaceAll("[手机号]");
        text = ID_CARD.matcher(text).replaceAll("[身份证号]");
        text = IP.matcher(text).replaceAll("[IP地址]");
        text = SECRET_QUERY.matcher(text).replaceAll("$1=[访问凭证]");
        String[] lines = text.replace('\u3000', ' ').split("\\n");
        List<String> normalized = new ArrayList<>();
        for (String line : lines) {
            String value = SPACES.matcher(line).replaceAll(" ").trim();
            if (!value.isEmpty()) normalized.add(value);
        }
        return String.join("\n", normalized).trim();
    }

    private String normalizeSender(String sender) {
        if (sender == null) return null;
        return switch (sender.toLowerCase(Locale.ROOT)) {
            case "customer" -> "customer";
            case "agent" -> "agent";
            default -> null;
        };
    }

    private boolean isNoise(String content) {
        String compact = content.replaceAll("[\\p{P}\\p{S}\\s]+", "");
        if (compact.isEmpty() || !MEANINGFUL.matcher(compact).find() || NOISE_TEXTS.contains(compact)) return true;
        return SYSTEM_NOISE.stream().anyMatch(compact::contains);
    }

    private CleanedSegment segment(int number, String customer, String agent, Set<String> sourceMessageIds) {
        int score = score(customer, agent);
        String status;
        String reason = null;
        if (customer.isBlank()) {
            status = "INVALID";
            reason = "NO_CUSTOMER_QUESTION";
        } else if (agent.isBlank()) {
            status = "KNOWLEDGE_GAP";
            reason = "NO_AGENT_ANSWER";
        } else if (!hasClearQuestion(customer)) {
            status = "INVALID";
            reason = "NO_CLEAR_QUESTION";
        } else if (isGenericAgentReply(agent)) {
            status = "INVALID";
            reason = "GENERIC_AGENT_REPLY";
        } else if (score >= 75) {
            status = "ELIGIBLE";
        } else if (score >= 60) {
            status = "CANDIDATE";
        } else {
            status = "INVALID";
            reason = "LOW_QUALITY";
        }
        String transcript = "客户：" + customer + (agent.isBlank() ? "" : "\n客服：" + agent);
        return new CleanedSegment(number, customer, agent, transcript, score, status, reason,
                agent.isBlank(), CLEANING_VERSION, List.copyOf(sourceMessageIds));
    }

    public boolean isValidConversation(List<CleanedSegment> segments) {
        return segments.stream().anyMatch(segment ->
                "ELIGIBLE".equals(segment.validityStatus()) || "CANDIDATE".equals(segment.validityStatus()));
    }

    private int score(String customer, String agent) {
        if (customer.isBlank() || agent.isBlank()) return 0;
        int score = customer.length() >= 12 ? 25 : customer.length() >= 6 ? 15 : 5;
        score += agent.length() >= 20 ? 15 : agent.length() >= 8 ? 8 : 3;
        double overlap = characterOverlap(customer, agent);
        score += overlap >= 0.12 ? 25 : overlap >= 0.06 ? 15 : 0;
        score += STEP_WORDS.matcher(agent).find() ? 20 : 0;
        score += RESULT_WORDS.matcher(agent).find() ? 10 : 0;
        score += customer.length() + agent.length() <= 2000 ? 5 : 0;
        return Math.min(score, 100);
    }

    private boolean hasClearQuestion(String customer) {
        return customer.length() >= 6 && (QUESTION_SIGNAL.matcher(customer).find()
                || customer.indexOf('?') >= 0 || customer.indexOf('？') >= 0);
    }

    private boolean isGenericAgentReply(String agent) {
        return GENERIC_AGENT_REPLY.matcher(agent.replace("\n", "").trim()).matches();
    }

    private double characterOverlap(String customer, String agent) {
        Set<Integer> questionChars = characters(customer);
        Set<Integer> answerChars = characters(agent);
        if (questionChars.isEmpty()) return 0;
        long common = questionChars.stream().filter(answerChars::contains).count();
        return (double) common / questionChars.size();
    }

    private Set<Integer> characters(String text) {
        Set<Integer> result = new LinkedHashSet<>();
        text.codePoints().filter(Character::isLetterOrDigit).forEach(result::add);
        return result;
    }

    private void append(StringBuilder target, String content) {
        if (!target.isEmpty()) target.append('\n');
        target.append(content);
    }

    private record Turn(String sender, String content, List<String> sourceMessageIds) {}
    public record CleanedSegment(int segmentNo, String customerText, String agentText, String cleanedTranscript,
                                 int qualityScore, String validityStatus, String invalidReason, boolean knowledgeGap,
                                 String cleaningVersion, List<String> sourceMessageIds) {}
}
