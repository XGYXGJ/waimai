<template>
  <div class="chat-page">
    <van-nav-bar title="AI 智能客服" left-arrow @click-left="$router.back()" />

    <!-- 会话区：卡片化消息流 + 动态业务工具卡片 + 二次确认 -->
    <div class="chat-body" ref="chatBodyRef">
      <div class="chat-hero">
        <span class="chat-hero-icon">
          <van-icon name="service-o" size="18" />
        </span>
        <div class="chat-hero-text">
          <h2 class="chat-hero-title">小饿智能助手</h2>
          <p class="chat-hero-sub">支持直接查询订单、追踪骑手、搜索商家与快捷售后</p>
        </div>
      </div>

      <!-- 快捷提问引导：方便一键体验 AI 业务工具卡片 -->
      <div class="quick-prompts" v-if="!messages.length">
        <button
          v-for="q in quickPrompts"
          :key="q"
          type="button"
          class="quick-chip"
          @click="sendQuick(q)"
        >{{ q }}</button>
      </div>

      <div class="msg-list" v-if="messages.length">
        <div
          class="message"
          v-for="(m, i) in messages"
          :key="i"
          :class="m.role === 'user' ? 'user' : 'assistant'"
        >
          <span class="bubble-avatar" v-if="m.role !== 'user'">
            <van-icon name="service-o" size="14" />
          </span>

          <div class="msg-stack">
            <div class="bubble">{{ m.content }}</div>

            <!-- 工具调用徽标（便于观察大模型决策轨迹） -->
            <div class="tool-trace" v-if="m.toolCalls && m.toolCalls.length">
              <span class="tool-pill" v-for="(tc, idx) in m.toolCalls" :key="idx">
                <van-icon :name="tc.success ? 'passed' : 'warning-o'" size="11" />
                {{ tc.toolName }}
              </span>
            </div>

            <!-- 动态业务卡片 -->
            <CardRenderer
              v-for="(card, cIdx) in (m.cards || [])"
              :key="cIdx"
              :card="card"
              @tool-action="onToolAction"
            />

            <!-- 高风险操作二次确认卡片 -->
            <div
              class="confirm-card"
              v-for="(pc, pIdx) in (m.pendingConfirmations || [])"
              :key="pIdx"
            >
              <div class="confirm-title">
                <van-icon name="shield-o" size="14" />
                <span>需要确认：{{ pc.label }}</span>
              </div>
              <p class="confirm-text">{{ pc.confirmText }}</p>
              <div class="confirm-actions" v-if="!pc.resolved">
                <van-button size="small" round plain @click="cancelConfirmation(pc)">取消</van-button>
                <van-button
                  size="small"
                  round
                  type="danger"
                  :loading="pc.loading"
                  @click="approveConfirmation(pc)"
                >确认{{ pc.label }}</van-button>
              </div>
              <div class="confirm-done" v-else>{{ pc.resolvedText }}</div>
            </div>
          </div>
        </div>

        <div class="message assistant" v-if="sending">
          <span class="bubble-avatar">
            <van-icon name="service-o" size="14" />
          </span>
          <div class="bubble typing">小饿正在查询处理中...</div>
        </div>
      </div>

      <van-empty v-else description="试试点击上方快捷提问，或直接输入你的需求" />
    </div>

    <!-- 输入区 -->
    <div class="chat-input">
      <van-field
        v-model="input"
        class="chat-field"
        placeholder="输入你的问题，如：查一下我的订单..."
        @keyup.enter="send"
      />
      <van-button
        type="primary"
        color="var(--wm-primary)"
        round
        size="small"
        :disabled="sending"
        @click="send"
      >
        <van-icon name="guide-o" size="16" />
        <span class="send-text">发送</span>
      </van-button>
    </div>
  </div>
</template>

<script setup lang="ts">
import { nextTick, ref } from 'vue';
import { showToast } from 'vant';
import { getSavedLocation } from '@waimai/shared';
import {
  apiAiToolExecute,
  apiChat,
  type AiCardData,
  type AiPendingConfirmation,
} from '@/api';
import CardRenderer from '@/components/CardRenderer.vue';

interface ConfirmationItem extends AiPendingConfirmation {
  loading?: boolean;
  resolved?: boolean;
  resolvedText?: string;
}

interface ChatItem {
  role: 'user' | 'assistant';
  content: string;
  cards?: AiCardData[];
  pendingConfirmations?: ConfirmationItem[];
  toolCalls?: { toolName: string; success: boolean; errorCode?: string }[];
}

const quickPrompts = [
  '查一下我最近的订单',
  '附近有什么好吃的商家？',
  '查看我的收货地址',
  '帮我看看骑手到哪了',
];

const messages = ref<ChatItem[]>([]);
const input = ref('');
const sending = ref(false);
const chatBodyRef = ref<HTMLElement | null>(null);

async function scrollToBottom() {
  await nextTick();
  if (chatBodyRef.value) {
    chatBodyRef.value.scrollTop = chatBodyRef.value.scrollHeight;
  }
}

function sendQuick(text: string) {
  input.value = text;
  send();
}

async function send() {
  const text = input.value.trim();
  if (!text || sending.value) return;
  messages.value.push({ role: 'user', content: text });
  input.value = '';
  sending.value = true;
  await scrollToBottom();

  try {
    const loc = getSavedLocation();
    const res = await apiChat(text, loc ? { lng: loc.lng, lat: loc.lat } : undefined);
    messages.value.push({
      role: 'assistant',
      content: res.reply || '这个问题我转人工客服为您处理啦~',
      cards: res.cards || [],
      pendingConfirmations: (res.pendingConfirmations || []).map((p) => ({ ...p })),
      toolCalls: res.toolCalls || [],
    });
  } catch {
    messages.value.push({ role: 'assistant', content: '网络异常，请稍后再试' });
  } finally {
    sending.value = false;
    await scrollToBottom();
  }
}

async function onToolAction(payload: { toolName: string; args: Record<string, any>; confirmed: boolean }) {
  try {
    const res = await apiAiToolExecute(payload.toolName, payload.args, payload.confirmed);
    if (res.errorCode === 'REQUIRES_CONFIRMATION') {
      messages.value.push({
        role: 'assistant',
        content: '该操作需要您的二次确认：',
        pendingConfirmations: [
          {
            toolName: payload.toolName,
            label: payload.toolName,
            args: payload.args,
            confirmText: res.data?.confirmText || res.message || '确定继续执行该操作吗？',
          },
        ],
      });
    } else if (res.success) {
      messages.value.push({
        role: 'assistant',
        content: res.message || '操作已完成',
        cards: res.card ? [res.card] : [],
        toolCalls: [{ toolName: payload.toolName, success: true }],
      });
    } else {
      showToast(res.message || '操作失败');
      messages.value.push({
        role: 'assistant',
        content: res.message || '操作未能完成，请稍后重试',
      });
    }
  } catch (e: any) {
    showToast(e?.message || '操作失败');
  } finally {
    await scrollToBottom();
  }
}

async function approveConfirmation(pc: ConfirmationItem) {
  pc.loading = true;
  try {
    const res = await apiAiToolExecute(pc.toolName, pc.args, true);
    pc.resolved = true;
    pc.resolvedText = res.success ? `已确认执行「${pc.label}」` : `执行失败：${res.message || '请稍后重试'}`;
    messages.value.push({
      role: 'assistant',
      content: res.success ? (res.message || `已为您完成「${pc.label}」`) : (res.message || '执行失败'),
      cards: res.card ? [res.card] : [],
      toolCalls: [{ toolName: pc.toolName, success: res.success, errorCode: res.errorCode }],
    });
  } catch (e: any) {
    showToast(e?.message || '执行失败');
  } finally {
    pc.loading = false;
    await scrollToBottom();
  }
}

function cancelConfirmation(pc: ConfirmationItem) {
  pc.resolved = true;
  pc.resolvedText = '已取消该操作';
}
</script>

<style scoped>
.chat-page {
  display: flex;
  flex-direction: column;
  height: calc(100vh - 50px);
  background: var(--wm-bg-page);
}

.chat-body {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: var(--wm-space-3);
}

.chat-hero {
  display: flex;
  align-items: center;
  gap: var(--wm-space-3);
  margin-bottom: var(--wm-space-3);
  padding: var(--wm-space-4);
  background: var(--wm-bg-card);
  border-radius: var(--wm-radius-lg);
  box-shadow: var(--wm-shadow-1);
}

.chat-hero-icon {
  flex: 0 0 40px;
  width: 40px;
  height: 40px;
  display: grid;
  place-items: center;
  border-radius: var(--wm-radius-full);
  background: var(--wm-primary-50);
  color: var(--wm-primary);
}

.chat-hero-text {
  flex: 1;
  min-width: 0;
}

.chat-hero-title {
  font-size: var(--wm-font-lg);
  font-weight: 600;
  line-height: var(--wm-leading-tight);
  color: var(--wm-text-1);
}

.chat-hero-sub {
  margin-top: var(--wm-space-1);
  font-size: var(--wm-font-sm);
  color: var(--wm-text-3);
}

.quick-prompts {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: var(--wm-space-3);
}

.quick-chip {
  border: 1px solid var(--wm-border);
  background: var(--wm-bg-card);
  color: var(--wm-text-2);
  border-radius: 999px;
  padding: 6px 12px;
  font-size: 12px;
  cursor: pointer;
  box-shadow: var(--wm-shadow-1);
}

.msg-list {
  display: flex;
  flex-direction: column;
  gap: var(--wm-space-3);
}

.message {
  display: flex;
  align-items: flex-start;
  gap: var(--wm-space-2);
  min-width: 0;
}

.message.user {
  justify-content: flex-end;
}

.message.assistant {
  justify-content: flex-start;
}

.msg-stack {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-width: 82%;
  min-width: 0;
}

.message.user .msg-stack {
  align-items: flex-end;
}

.message.assistant .msg-stack {
  align-items: flex-start;
}

.bubble-avatar {
  flex: 0 0 26px;
  width: 26px;
  height: 26px;
  margin-top: 4px;
  display: grid;
  place-items: center;
  border-radius: var(--wm-radius-full);
  background: var(--wm-primary-50);
  color: var(--wm-primary);
}

.bubble {
  padding: var(--wm-space-3) var(--wm-space-4);
  border-radius: var(--wm-radius-lg);
  font-size: var(--wm-font-md);
  line-height: var(--wm-leading-normal);
  word-break: break-word;
}

.message.user .bubble {
  background: var(--wm-primary);
  color: #fff;
  border-bottom-right-radius: var(--wm-radius-sm);
}

.message.assistant .bubble {
  background: var(--wm-bg-card);
  color: var(--wm-text-2);
  border: 1px solid var(--wm-border);
  border-bottom-left-radius: var(--wm-radius-sm);
}

.bubble.typing {
  color: var(--wm-text-3);
  font-style: italic;
}

.tool-trace {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.tool-pill {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--wm-primary-50);
  color: var(--wm-primary);
  font-size: 11px;
}

.confirm-card {
  width: 100%;
  max-width: 310px;
  padding: 10px 12px;
  background: #fff7ed;
  border: 1px solid #fed7aa;
  border-radius: var(--wm-radius-lg);
}

.confirm-title {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 13px;
  font-weight: 600;
  color: #c2410c;
}

.confirm-text {
  margin: 6px 0 10px;
  font-size: 12px;
  color: var(--wm-text-2);
}

.confirm-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.confirm-done {
  font-size: 12px;
  color: var(--wm-text-3);
}

.chat-input {
  flex-shrink: 0;
  display: flex;
  align-items: center;
  gap: var(--wm-space-2);
  padding: var(--wm-space-2) var(--wm-space-3);
  padding-bottom: calc(var(--wm-space-2) + env(safe-area-inset-bottom));
  background: var(--wm-bg-card);
  border-top: 1px solid var(--wm-border);
}

.chat-field {
  flex: 1;
  min-width: 0;
  min-height: var(--wm-tap-min);
  padding: var(--wm-space-1) var(--wm-space-3);
  border-radius: var(--wm-radius-full);
  background: var(--wm-bg-page);
  font-size: var(--wm-font-md);
}

.send-text {
  margin-left: var(--wm-space-1);
  font-size: var(--wm-font-sm);
}

.chat-input :deep(.van-button) {
  min-height: var(--wm-tap-min);
}
</style>
