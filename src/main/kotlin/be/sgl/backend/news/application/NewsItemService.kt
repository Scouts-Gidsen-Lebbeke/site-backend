package be.sgl.backend.news.application

import be.sgl.backend.news.domain.NewsItemNotFoundException
import be.sgl.backend.news.domain.entity.NewsItem
import be.sgl.backend.news.domain.repository.NewsItemRepository
import be.sgl.backend.news.web.dto.CreateOrUpdateNewsItemRequest
import be.sgl.backend.news.web.dto.NewsItemDTO
import be.sgl.backend.shared.image.ImageService
import be.sgl.backend.shared.image.ImageService.ImageDirectory.*
import be.sgl.backend.shared.util.nullIfBlank
import org.springframework.stereotype.Service

@Service
class NewsItemService(
    private val newsItemRepository: NewsItemRepository,
    private val imageService: ImageService
) {

    fun getVisibleItems(): List<NewsItemDTO> {
        return newsItemRepository.getNewsItemByVisibleTrue().map(NewsItemDTO::of)
    }

    fun getNewsItemDTOById(id: Int): NewsItemDTO {
        return NewsItemDTO.of(getNewsItemById(id))
    }

    fun createNewsItem(request: CreateOrUpdateNewsItemRequest): NewsItemDTO {
        val item = NewsItem()
        request.title?.let { item.title = it }
        request.content?.let { item.content = it }
        item.image = request.image.nullIfBlank()
        item.image?.let { imageService.move(it, TEMPORARY, NEWS_ITEMS) }
        return NewsItemDTO.of(newsItemRepository.save(item))
    }

    fun updateNewsItem(id: Int, request: CreateOrUpdateNewsItemRequest): NewsItemDTO {
        val item = getNewsItemById(id)
        request.title?.let { item.title = it }
        request.content?.let { item.content = it }
        if (item.image != request.image.nullIfBlank()) {
            item.image?.let { imageService.delete(NEWS_ITEMS, it) }
            request.image.nullIfBlank()?.let { imageService.move(it, TEMPORARY, NEWS_ITEMS) }
            item.image = request.image.nullIfBlank()
        }
        return NewsItemDTO.of(newsItemRepository.save(item))
    }

    fun deleteNewsItem(id: Int) {
        val item = getNewsItemById(id)
        item.image?.let { imageService.delete(NEWS_ITEMS, it) }
        newsItemRepository.delete(item)
    }

    private fun getNewsItemById(id: Int): NewsItem {
        return newsItemRepository.findById(id).orElseThrow { NewsItemNotFoundException() }
    }
}