import { onBeforeUnmount, ref } from 'vue'

const PROGRESS_TICK_MS = 240

export const useFakeAiProgress = () => {
  const progressValue = ref(0)
  let timer = null

  const clearTimer = () => {
    if (timer !== null) {
      window.clearInterval(timer)
      timer = null
    }
  }

  const resetProgress = () => {
    clearTimer()
    progressValue.value = 0
  }

  const startProgress = () => {
    clearTimer()
    progressValue.value = 8

    timer = window.setInterval(() => {
      const currentValue = progressValue.value
      const step = currentValue < 38
        ? 8
        : currentValue < 68
          ? 4
          : 1.2

      progressValue.value = Math.min(93, Number((currentValue + step + Math.random() * 1.5).toFixed(1)))
    }, PROGRESS_TICK_MS)
  }

  const finishProgress = async () => {
    clearTimer()
    progressValue.value = 100
    await new Promise((resolve) => {
      window.setTimeout(resolve, 180)
    })
  }

  onBeforeUnmount(() => {
    clearTimer()
  })

  return {
    progressValue,
    startProgress,
    finishProgress,
    resetProgress
  }
}
