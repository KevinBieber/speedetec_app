package com.speedetec.app.classification

/**
 * 基于关键词的离线聊天场景分类（可后续替换为 TFLite 文本分类模型）。
 */
object SceneClassifier {

    enum class Scene(val label: String) {
        WORK("工作沟通"),
        SHOPPING("购物消费"),
        STUDY("学习讨论"),
        DAILY("日常闲聊"),
        OTHER("其他")
    }

    private val rules = listOf(
        Scene.WORK to listOf("会议", "项目", "汇报", "客户", "合同", "加班", "老板", "同事", "方案", "deadline"),
        Scene.SHOPPING to listOf("买", "订单", "快递", "付款", "退款", "商品", "打折", "外卖", "配送"),
        Scene.STUDY to listOf("考试", "作业", "课程", "老师", "论文", "复习", "题目", "学习", "培训"),
        Scene.DAILY to listOf("吃饭", "天气", "周末", "电影", "游戏", "旅游", "健身", "睡觉", "你好", "怎么样")
    )

    fun classify(text: String): Scene {
        if (text.isBlank()) return Scene.OTHER

        var bestScene = Scene.OTHER
        var bestScore = 0

        for ((scene, keywords) in rules) {
            val score = keywords.count { text.contains(it) }
            if (score > bestScore) {
                bestScore = score
                bestScene = scene
            }
        }

        return if (bestScore > 0) bestScene else Scene.OTHER
    }
}
