import { useState } from 'react'

// The room's photos: one large, and all of them small underneath. Clicking a small one makes it the large one.
// A photo that can't be loaded: a text in place of the large one, an empty box for the small one.
// `images` are links, in the Provider Portal's order. With a single photo there is nothing to choose, so no small ones.

export function RoomGallery({ images, roomName }) {
  const [selected, setSelected] = useState(0) // the place of the large photo in the list
  const [failed, setFailed] = useState([]) // the links that couldn't be loaded
  const markFailed = (image) => setFailed((links) => [...links, image])

  if (images.length === 0) {
    return <EmptyPhoto>No photos yet</EmptyPhoto>
  }

  return (
    <div className="flex flex-col gap-3">
      {failed.includes(images[selected]) ? (
        <EmptyPhoto>This photo can't be loaded</EmptyPhoto>
      ) : (
        <img
          src={images[selected]}
          alt={`${roomName}, photo ${selected + 1} of ${images.length}`}
          onError={() => markFailed(images[selected])}
          className="aspect-video w-full rounded-md object-cover"
        />
      )}
      {images.length > 1 && (
        <div className="grid grid-cols-3 gap-3">
          {images.map((image, index) => (
            <button
              key={image}
              type="button"
              aria-label={`Show photo ${index + 1}`}
              aria-pressed={index === selected}
              onClick={() => setSelected(index)}
              className={`cursor-pointer overflow-hidden rounded-md border-2 p-0 ${index === selected ? 'border-primary' : 'border-transparent'}`}
            >
              {failed.includes(image) ? (
                <span className="block aspect-video w-full bg-gray-100" />
              ) : (
                <img src={image} alt="" onError={() => markFailed(image)} className="block aspect-video w-full object-cover" />
              )}
            </button>
          ))}
        </div>
      )}
    </div>
  )
}

const EmptyPhoto = ({ children }) => (
  <div className="flex aspect-video items-center justify-center rounded-md border border-dashed border-slate-300 text-gray-600">{children}</div>
)
