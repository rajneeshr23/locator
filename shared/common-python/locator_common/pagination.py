import math
from typing import Generic, TypeVar

from pydantic import BaseModel

T = TypeVar("T")


class PageMetadata(BaseModel):
    page: int
    size: int
    totalElements: int
    totalPages: int
    hasNext: bool
    hasPrevious: bool

    @classmethod
    def create(cls, page: int, size: int, total_elements: int) -> "PageMetadata":
        safe_size = max(size, 1)
        total_pages = math.ceil(total_elements / safe_size) if total_elements > 0 else 0
        return cls(
            page=page,
            size=size,
            totalElements=total_elements,
            totalPages=total_pages,
            hasNext=page + 1 < total_pages,
            hasPrevious=page > 0,
        )


class PageResponse(BaseModel, Generic[T]):
    items: list[T]
    pagination: PageMetadata

    @classmethod
    def create(cls, items: list[T], page: int, size: int, total_elements: int) -> "PageResponse[T]":
        return cls(items=items, pagination=PageMetadata.create(page, size, total_elements))
