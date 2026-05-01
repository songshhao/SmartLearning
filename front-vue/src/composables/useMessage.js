/**
 * 文件说明：消息组合式函数，封装私聊/群聊状态、会话与发送逻辑。
 */

import { ref, onUnmounted, computed } from 'vue'
import { Client as StompConnection } from '@stomp/stompjs'
import SockJS from 'sockjs-client'

// 统一封装消息中心的 STOMP 连接、订阅、发送和断开逻辑。
export function useMessage() {
    // 连接状态会直接影响消息页的在线提示与重连判断。
    const status = ref('DISCONNECTED') // CONNECTING, CONNECTED, DISCONNECTED
    const connection = ref(null)
    const subscriptions = new Map()
    const subscriptionCallbacks = new Map()

    // 建立 STOMP 连接：把 token 同时带到握手 URL 和 connectHeaders，兼容后端不同解析方式。
    const connect = () => {
        if (connection.value && connection.value.connected) return

        status.value = 'CONNECTING'
        // 这里统一走 SockJS，既兼容浏览器差异，也方便和 Spring WebSocket 配置对齐。
        const token = localStorage.getItem('token')
        const socketUrl = token
            ? `/ws/connect?token=${encodeURIComponent(token)}`
            : '/ws/connect'
        const socket = new SockJS(socketUrl)

        const stompClient = new StompConnection({
            webSocketFactory: () => socket,
            connectHeaders: token
                ? {
                    Authorization: `Bearer ${token}`
                }
                : {},
            debug: (str) => {
                console.log('STOMP: ' + str)
            },
            reconnectDelay: 5000,
            heartbeatIncoming: 4000,
            heartbeatOutgoing: 4000,
        })

        stompClient.onConnect = () => {
            status.value = 'CONNECTED'
            console.log('Connected to STOMP')
            subscriptionCallbacks.forEach((callback, destination) => {
                subscribe(destination, callback)
            })
        }

        stompClient.onStompError = (frame) => {
            console.error('STOMP Error', frame.headers['message'])
            status.value = 'ERROR'
        }

        stompClient.onWebSocketClose = () => {
            status.value = 'DISCONNECTED'
        }

        stompClient.activate()
        connection.value = stompClient
    }

    // 同一个 destination 只保留一个订阅，避免页面重复进入时收到重复消息。
    const subscribe = (destination, callback) => {
        if (!connection.value) return
        subscriptionCallbacks.set(destination, callback)

        if (!connection.value.connected) return null

        // 如果之前已经订阅过同一路径，先取消旧订阅再重新绑定。
        if (subscriptions.has(destination)) {
            subscriptions.get(destination).unsubscribe()
        }

        const sub = connection.value.subscribe(destination, (message) => {
            const body = JSON.parse(message.body)
            console.log(`STOMP BODY [${destination}]:`, body)
            callback(body)
        })

        subscriptions.set(destination, sub)
        return sub
    }

    // 单独取消某一路径订阅，便于切换会话时复用现有连接。
    const unsubscribe = (destination) => {
        subscriptionCallbacks.delete(destination)
        if (!subscriptions.has(destination)) return

        subscriptions.get(destination).unsubscribe()
        subscriptions.delete(destination)
    }

    // 发送前先检查连接状态，避免页面刚初始化时把消息丢掉。
    const send = (destination, body) => {
        if (!connection.value || !connection.value.connected) {
            console.error('STOMP connection not ready')
            return false
        }

        connection.value.publish({
            destination,
            body: JSON.stringify(body)
        })
        return true
    }

    // 组件卸载或切换会话时主动释放订阅和连接，避免内存泄漏与重复回调。
    const disconnect = () => {
        if (connection.value) {
            subscriptions.forEach(sub => sub.unsubscribe())
            subscriptions.clear()
            subscriptionCallbacks.clear()
            connection.value.deactivate()
            connection.value = null
            status.value = 'DISCONNECTED'
        }
    }

    onUnmounted(() => {
        disconnect()
    })

    const isConnected = computed(() => status.value === 'CONNECTED')

    return {
        status,
        isConnected,
        connect,
        subscribe,
        unsubscribe,
        send,
        disconnect
    }
}
