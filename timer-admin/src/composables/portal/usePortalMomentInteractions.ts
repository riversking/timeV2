import { nextTick, ref, type Ref } from "vue";
import { ElMessage } from "element-plus";
import {
  addMomentComment,
  getMomentDetail,
  getMomentComments,
  recordMomentShare,
} from "@/api/portal";
import { useClientAuth } from "./useClientAuth";
import type { CommentItem, MomentItem, MomentShareUser } from "@/types/portal/portalMomentTypes";

const COMMENT_PAGE_SIZE = 10;

export function usePortalMomentInteractions(options: {
  moments: Ref<MomentItem[]>;
  focusCommentInput: () => void;
}) {
  const { clientUsername, isClientLoggedIn, openLoginDialog } = useClientAuth();

  const quickCommentVisible = ref(false);
  const quickCommentMoment = ref<MomentItem | null>(null);
  const quickCommentContent = ref("");
  const quickCommentSubmitting = ref(false);

  const detailVisible = ref(false);
  const detailMoment = ref<MomentItem | null>(null);
  const detailShareUsers = ref<MomentShareUser[]>([]);
  const detailLoading = ref(false);
  const detailTab = ref<"share" | "comment">("comment");
  const replyTarget = ref<CommentItem | null>(null);

  const comments = ref<CommentItem[]>([]);
  const commentTotal = ref(0);
  const commentTopTotal = ref(0);
  const commentPageNum = ref(0);
  const commentLoading = ref(false);
  const commentContent = ref("");
  const commentSubmitting = ref(false);

  function openQuickComment(moment: MomentItem) {
    if (!isClientLoggedIn.value) {
      ElMessage.warning("评论需要登录");
      openLoginDialog();
      return;
    }
    quickCommentMoment.value = moment;
    quickCommentContent.value = "";
    quickCommentVisible.value = true;
  }

  async function submitQuickComment() {
    const moment = quickCommentMoment.value;
    if (!moment) return;
    if (!isClientLoggedIn.value) {
      openLoginDialog();
      return;
    }
    const text = quickCommentContent.value.trim();
    if (!text) {
      ElMessage.warning("请输入评论内容");
      return;
    }
    if (quickCommentSubmitting.value) return;
    quickCommentSubmitting.value = true;
    try {
      const res = await addMomentComment({ momentId: Number(moment.id), content: text });
      if (res.code !== 200 || !res.data?.comment) {
        ElMessage.error(res.message || "评论失败");
        return;
      }
      applyCommentCount(Number(moment.id), Number(res.data.commentCount || 0));
      quickCommentContent.value = "";
      quickCommentVisible.value = false;
      ElMessage.success("评论成功");
    } catch (error) {
      console.error("发表评论失败:", error);
      ElMessage.error("评论失败，请稍后重试");
    } finally {
      quickCommentSubmitting.value = false;
    }
  }

  async function openDetail(moment: MomentItem) {
    detailMoment.value = moment;
    detailShareUsers.value = [];
    detailVisible.value = true;
    detailLoading.value = true;
    detailTab.value = "comment";
    replyTarget.value = null;
    commentContent.value = "";
    comments.value = [];
    commentTotal.value = Number(moment.commentCount || 0);
    commentTopTotal.value = 0;
    commentPageNum.value = 0;
    try {
      const res = await getMomentDetail({
        momentId: Number(moment.id),
        viewerId: clientUsername.value || undefined,
      });
      if (res.code === 200 && res.data?.moment) {
        detailMoment.value = res.data.moment;
        detailShareUsers.value = res.data.shareUsers || [];
        syncMomentCounters(res.data.moment);
      } else {
        ElMessage.error(res.message || "加载动态详情失败");
      }
    } catch (error) {
      console.error("加载动态详情失败:", error);
      ElMessage.error("加载动态详情失败，请稍后重试");
    } finally {
      detailLoading.value = false;
    }
    await loadCommentPage(true);
  }

  /** 别人的评论才可点击回复 */
  function canReply(comment: CommentItem) {
    return comment.userId !== clientUsername.value;
  }

  function startReply(comment: CommentItem) {
    if (!canReply(comment)) return;
    if (!isClientLoggedIn.value) {
      openLoginDialog();
      return;
    }
    replyTarget.value = comment;
    nextTick(() => options.focusCommentInput());
  }

  function cancelReply() {
    replyTarget.value = null;
  }

  async function loadCommentPage(reset: boolean) {
    const moment = detailMoment.value;
    if (!moment || commentLoading.value) return;
    commentLoading.value = true;
    const nextPage = reset ? 1 : commentPageNum.value + 1;
    try {
      const res = await getMomentComments({
        momentId: Number(moment.id),
        currentPage: nextPage,
        pageSize: COMMENT_PAGE_SIZE,
      });
      if (res.code !== 200) {
        ElMessage.error(res.message || "加载评论失败");
        return;
      }
      const batch: CommentItem[] = res.data?.comments || [];
      commentTotal.value = Number(res.data?.total ?? commentTotal.value);
      commentTopTotal.value = Number(res.data?.topLevelTotal ?? batch.length);
      if (reset) {
        comments.value = batch;
      } else {
        const seen = new Set(comments.value.map((item) => String(item.id)));
        comments.value = [...comments.value, ...batch.filter((item) => !seen.has(String(item.id)))];
      }
      commentPageNum.value = nextPage;
    } catch (error) {
      console.error("加载评论失败:", error);
      ElMessage.error("加载评论失败，请稍后重试");
    } finally {
      commentLoading.value = false;
    }
  }

  async function submitDetailComment() {
    const moment = detailMoment.value;
    if (!moment) return;
    if (!isClientLoggedIn.value) {
      openLoginDialog();
      return;
    }
    const text = commentContent.value.trim();
    if (!text) {
      ElMessage.warning("请输入评论内容");
      return;
    }
    if (commentSubmitting.value) return;
    commentSubmitting.value = true;
    try {
      const res = await addMomentComment({
        momentId: Number(moment.id),
        content: text,
        parentId: replyTarget.value ? Number(replyTarget.value.id) : undefined,
      });
      if (res.code !== 200 || !res.data?.comment) {
        ElMessage.error(res.message || "评论失败");
        return;
      }
      const saved: CommentItem = res.data.comment;
      if (replyTarget.value) {
        const root = comments.value.find((item) => Number(item.id) === Number(saved.parentId || 0));
        if (root) {
          root.replies = [...(root.replies || []), saved];
        } else {
          await loadCommentPage(true);
        }
      } else {
        comments.value = [saved, ...comments.value];
        commentTopTotal.value += 1;
      }
      commentTotal.value = Number(res.data.commentCount || commentTotal.value + 1);
      commentContent.value = "";
      replyTarget.value = null;
      applyCommentCount(Number(moment.id), commentTotal.value);
      ElMessage.success("评论成功");
    } catch (error) {
      console.error("发表评论失败:", error);
      ElMessage.error("评论失败，请稍后重试");
    } finally {
      commentSubmitting.value = false;
    }
  }

  function applyCommentCount(momentId: number, count: number) {
    if (detailMoment.value && Number(detailMoment.value.id) === momentId) {
      detailMoment.value.commentCount = count;
    }
    const target = options.moments.value.find((item) => Number(item.id) === momentId);
    if (target) target.commentCount = count;
  }

  function applyShareCount(momentId: number, count: number) {
    if (detailMoment.value && Number(detailMoment.value.id) === momentId) {
      detailMoment.value.shareCount = count;
    }
    const target = options.moments.value.find((item) => Number(item.id) === momentId);
    if (target) target.shareCount = count;
  }

  /** 详情接口返回的是最新服务端状态，回填列表避免两处计数漂移 */
  function syncMomentCounters(source: MomentItem) {
    const target = options.moments.value.find((item) => Number(item.id) === Number(source.id));
    if (!target) return;
    target.likeCount = Number(source.likeCount || 0);
    target.commentCount = Number(source.commentCount || 0);
    target.shareCount = Number(source.shareCount || 0);
    target.liked = !!source.liked;
  }

  async function shareMoment(moment: MomentItem) {
    const url = window.location.href;
    const title = moment.userName ? `${moment.userName}的 NBA 动态` : "NBA 球迷动态";
    const text = moment.content?.trim() || "来看看这条 NBA 动态";
    let shared = false;
    try {
      if (typeof navigator.share === "function") {
        await navigator.share({ title, text, url });
        shared = true;
      } else if (navigator.clipboard?.writeText) {
        await navigator.clipboard.writeText(`${text} ${url}`);
        ElMessage.success("链接已复制");
        shared = true;
      } else {
        ElMessage.info(url);
      }
    } catch (error) {
      if (error instanceof DOMException && error.name === "AbortError") return;
      ElMessage.error("分享失败，请稍后重试");
      return;
    }
    if (shared) {
      await recordShare(moment);
    }
  }

  async function recordShare(moment: MomentItem) {
    if (!isClientLoggedIn.value) return;
    try {
      const res = await recordMomentShare({ momentId: Number(moment.id) });
      if (res.code !== 200) {
        console.error("记录分享失败:", res.message);
        return;
      }
      applyShareCount(Number(moment.id), Number(res.data?.shareCount || 0));
    } catch (error) {
      console.error("记录分享失败:", error);
    }
  }

  return {
    quickCommentVisible,
    quickCommentMoment,
    quickCommentContent,
    quickCommentSubmitting,
    detailVisible,
    detailMoment,
    detailShareUsers,
    detailLoading,
    detailTab,
    replyTarget,
    comments,
    commentTotal,
    commentTopTotal,
    commentLoading,
    commentContent,
    commentSubmitting,
    openQuickComment,
    submitQuickComment,
    openDetail,
    canReply,
    startReply,
    cancelReply,
    loadCommentPage,
    submitDetailComment,
    shareMoment,
  };
}
