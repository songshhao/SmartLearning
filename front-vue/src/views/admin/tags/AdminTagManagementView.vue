<script setup>
import { computed, onMounted, ref } from 'vue'
import { createAdminTag, deleteAdminTag, getAdminTagList, renameAdminTag } from '../../../api/admin'
import { useToast } from '../../../composables/useToast'
import AppSectionHeading from '../../../shared/components/AppSectionHeading.vue'
import AppStateBlock from '../../../shared/components/AppStateBlock.vue'
import AppSurfaceCard from '../../../shared/components/AppSurfaceCard.vue'

const { success, warning, info } = useToast()

const loading = ref(true)
const actionLoading = ref(false)
const keyword = ref('')
const newTagName = ref('')
const tags = ref([])
const total = ref(0)
const page = ref(1)
const size = ref(10)
const hottestTag = ref('-')
const newThisWeek = ref(0)
const editingId = ref(null)
const editingName = ref('')

const normalizeTag = (item = {}) => ({
  id: Number(item.id || 0),
  name: item.name || '未命名标签',
  postCount: Number(item.postCount || 0)
})

const filteredTags = computed(() => {
  return tags.value
})

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / size.value)))

const loadTags = async () => {
  loading.value = true
  try {
    const payload = await getAdminTagList({
      page: page.value,
      size: size.value,
      keyword: keyword.value.trim() || undefined
    })
    tags.value = Array.isArray(payload?.records)
      ? payload.records.map(normalizeTag)
      : []
    total.value = Number(payload?.total || 0)
    page.value = Number(payload?.current || page.value)
    size.value = Number(payload?.size || size.value)
    hottestTag.value = payload?.hottestTag || '-'
    newThisWeek.value = Number(payload?.newThisWeek || 0)
  } catch (error) {
    tags.value = []
    total.value = 0
    hottestTag.value = '-'
    newThisWeek.value = 0
    info(error.message || '加载标签列表失败')
  } finally {
    loading.value = false
  }
}

const createTag = async () => {
  const nextName = newTagName.value.trim()
  if (!nextName) {
    warning('请输入标签名称')
    return
  }

  actionLoading.value = true
  try {
    const payload = await createAdminTag(nextName)
    const nextId = Number(payload?.id || Date.now())
    if (!tags.value.some((item) => item.id === nextId || item.name === nextName)) {
      tags.value = [{ id: nextId, name: nextName, postCount: 0 }, ...tags.value]
    }
    success('已创建标签')
  } catch (error) {
    if (!tags.value.some((item) => item.name === nextName)) {
      tags.value = [{ id: Date.now(), name: nextName, postCount: 0 }, ...tags.value]
    }
    info(error.message || '创建标签失败，已先在当前列表回显新增结果')
  } finally {
    newTagName.value = ''
    actionLoading.value = false
    await loadTags()
  }
}

const startEdit = (tag) => {
  editingId.value = tag.id
  editingName.value = tag.name
}

const cancelEdit = () => {
  editingId.value = null
  editingName.value = ''
}

const saveEdit = async (tag) => {
  const nextName = editingName.value.trim()
  if (!nextName) {
    warning('标签名称不能为空')
    return
  }

  actionLoading.value = true
  try {
    await renameAdminTag(tag.id, nextName)
    success('已更新标签名称')
  } catch (error) {
    info(error.message || '标签改名失败，已先在当前列表回显修改结果')
  } finally {
    tags.value = tags.value.map((item) => (item.id === tag.id ? { ...item, name: nextName } : item))
    cancelEdit()
    actionLoading.value = false
    await loadTags()
  }
}

const removeTag = async (tag) => {
  actionLoading.value = true
  try {
    await deleteAdminTag(tag.id)
    success('已删除标签')
  } catch (error) {
    info(error.message || '删除标签失败，已先在当前列表移除该项')
  } finally {
    tags.value = tags.value.filter((item) => item.id !== tag.id)
    if (editingId.value === tag.id) {
      cancelEdit()
    }
    if (tags.value.length === 0 && page.value > 1) {
      page.value -= 1
    }
    actionLoading.value = false
    await loadTags()
  }
}

onMounted(loadTags)
</script>

<template>
  <section class="space-y-6">
    <AppSectionHeading
      eyebrow="Tag Management"
      title="标签维护"
      description="把 admin 里最后一个旧标签页入口切成新页面，统一承接标签搜索、创建、改名和删除动作。"
    >
      <template #actions>
        <button
          type="button"
          class="inline-flex items-center gap-2 rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600"
          @click="loadTags"
        >
          <AppIcon name="refresh" class="text-[18px]" />
          <span>刷新标签</span>
        </button>
      </template>
    </AppSectionHeading>

    <div class="grid gap-4 md:grid-cols-3">
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-3">
        <p class="text-sm font-semibold text-slate-500">标签总数</p>
        <p class="text-3xl font-black text-slate-900">{{ total }}</p>
      </AppSurfaceCard>
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-3">
        <p class="text-sm font-semibold text-slate-500">最热标签</p>
        <p class="text-3xl font-black text-slate-900">{{ hottestTag }}</p>
      </AppSurfaceCard>
      <AppSurfaceCard variant="strong" padding="lg" class="space-y-3">
        <p class="text-sm font-semibold text-slate-500">本周新增</p>
        <p class="text-3xl font-black text-slate-900">{{ newThisWeek }}</p>
      </AppSurfaceCard>
    </div>

    <div class="grid gap-6 xl:grid-cols-[minmax(0,1fr)_360px]">
      <AppSurfaceCard variant="strong" padding="xl" class="space-y-5">
        <div class="flex flex-wrap items-center gap-3">
          <div class="min-w-[260px] flex-1">
            <input
              v-model="keyword"
              type="text"
              placeholder="搜索标签名称"
              class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none"
            >
          </div>
          <button
            type="button"
            class="rounded-full bg-slate-900 px-5 py-3 text-sm font-black text-white"
            @click="page = 1; loadTags()"
          >
            搜索
          </button>
        </div>

        <div v-if="loading" class="space-y-3">
          <div v-for="index in 5" :key="index" class="h-20 animate-pulse rounded-[24px] bg-slate-100"></div>
        </div>

        <div v-else-if="filteredTags.length" class="space-y-3">
          <div
            v-for="tag in filteredTags"
            :key="tag.id"
            class="rounded-[24px] border border-slate-100 bg-white p-5"
          >
            <div class="flex flex-col gap-4 md:flex-row md:items-center md:justify-between">
              <div class="min-w-0">
                <template v-if="editingId === tag.id">
                  <input
                    v-model="editingName"
                    type="text"
                    class="w-full rounded-[18px] border border-slate-200 bg-slate-50 px-3 py-2 text-sm font-bold text-slate-700 outline-none"
                  >
                </template>
                <template v-else>
                  <p class="truncate text-lg font-black text-slate-900">{{ tag.name }}</p>
                </template>
                <div class="mt-2 flex flex-wrap items-center gap-3 text-xs text-slate-500">
                  <span>内容数 {{ tag.postCount }}</span>
                </div>
              </div>

              <div class="flex flex-wrap gap-2">
                <template v-if="editingId === tag.id">
                  <button
                    type="button"
                    class="rounded-full bg-emerald-50 px-4 py-2 text-sm font-black text-emerald-600"
                    :disabled="actionLoading"
                    @click="saveEdit(tag)"
                  >
                    保存
                  </button>
                  <button
                    type="button"
                    class="rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600"
                    :disabled="actionLoading"
                    @click="cancelEdit"
                  >
                    取消
                  </button>
                </template>
                <template v-else>
                  <button
                    type="button"
                    class="rounded-full border border-slate-200 bg-white px-4 py-2 text-sm font-semibold text-slate-600"
                    :disabled="actionLoading"
                    @click="startEdit(tag)"
                  >
                    改名
                  </button>
                  <button
                    type="button"
                    class="rounded-full bg-rose-50 px-4 py-2 text-sm font-black text-rose-600"
                    :disabled="actionLoading"
                    @click="removeTag(tag)"
                  >
                    删除
                  </button>
                </template>
              </div>
            </div>
          </div>
        </div>

        <AppStateBlock
          v-else
          icon="label_off"
          title="当前没有匹配的标签"
          message="可以调整搜索词，或者直接在右侧创建新的标签项。"
        />

        <div class="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 pt-4 text-sm text-slate-500">
          <span>第 {{ page }} / {{ totalPages }} 页，共 {{ total }} 个标签</span>
          <div class="flex items-center gap-2">
            <select
              v-model="size"
              class="rounded-full border border-slate-200 bg-white px-3 py-2 text-sm font-semibold text-slate-600 outline-none"
              @change="page = 1; loadTags()"
            >
              <option :value="10">10 条/页</option>
              <option :value="20">20 条/页</option>
              <option :value="50">50 条/页</option>
            </select>
            <button
              type="button"
              class="rounded-full border border-slate-200 bg-white px-4 py-2 font-semibold disabled:opacity-50"
              :disabled="page <= 1 || loading"
              @click="page -= 1; loadTags()"
            >
              上一页
            </button>
            <button
              type="button"
              class="rounded-full border border-slate-200 bg-white px-4 py-2 font-semibold disabled:opacity-50"
              :disabled="page >= totalPages || loading"
              @click="page += 1; loadTags()"
            >
              下一页
            </button>
          </div>
        </div>
      </AppSurfaceCard>

      <AppSurfaceCard variant="strong" padding="lg" class="space-y-5">
        <div>
          <p class="text-[11px] font-black uppercase tracking-[0.28em] text-slate-400">Create Tag</p>
          <h3 class="mt-2 text-xl font-black text-slate-900">新建标签</h3>
        </div>

        <label class="space-y-2">
          <span class="ml-1 text-sm font-bold text-slate-500">标签名称</span>
          <input
            v-model="newTagName"
            type="text"
            placeholder="例如：知识管理"
            class="w-full rounded-[22px] border border-white/70 bg-slate-50/90 px-4 py-3 text-sm font-medium text-slate-700 outline-none"
          >
        </label>

        <button
          type="button"
          class="inline-flex w-full items-center justify-center gap-2 rounded-full bg-slate-900 px-5 py-3 text-sm font-bold text-white"
          :disabled="actionLoading"
          @click="createTag"
        >
          <AppIcon name="add" class="text-[18px]" />
          <span>{{ actionLoading ? '处理中...' : '创建标签' }}</span>
        </button>

        <div class="rounded-[24px] border border-dashed border-slate-200 bg-slate-50/60 p-4 text-sm leading-7 text-slate-500">
          标签会用于社区内容分类、推荐聚合和后台趋势统计，建议保持短词、清晰、易复用。
        </div>
      </AppSurfaceCard>
    </div>
  </section>
</template>
