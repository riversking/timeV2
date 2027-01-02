import { onBeforeUnmount, ref } from "vue";

export function useRobotDrag() {
  const robotButton = ref<HTMLDivElement | null>(null);
  const robotPosition = ref({ right: 20, bottom: 20 });
  const isDragging = ref(false);
  const hasMoved = ref(false);
  const dragOffset = ref({ x: 0, y: 0 });

  const handleDrag = (e: MouseEvent) => {
    if (!isDragging.value) return;
    hasMoved.value = true;
    robotPosition.value.right = Math.max(
      0,
      Math.min(
        window.innerWidth - e.clientX - (60 - dragOffset.value.x),
        window.innerWidth - 60,
      ),
    );
    robotPosition.value.bottom = Math.max(
      0,
      Math.min(
        window.innerHeight - e.clientY - (60 - dragOffset.value.y),
        window.innerHeight - 60,
      ),
    );
  };

  const stopDrag = () => {
    isDragging.value = false;
    document.removeEventListener("mousemove", handleDrag);
    document.removeEventListener("mouseup", stopDrag);
    localStorage.setItem("robotPosition", JSON.stringify(robotPosition.value));
  };

  const startDrag = (e: MouseEvent) => {
    e.preventDefault();
    isDragging.value = true;
    hasMoved.value = false;
    if (robotButton.value) {
      const rect = robotButton.value.getBoundingClientRect();
      dragOffset.value = { x: e.clientX - rect.left, y: e.clientY - rect.top };
    }
    document.addEventListener("mousemove", handleDrag);
    document.addEventListener("mouseup", stopDrag);
  };

  function restorePosition() {
    const savedPosition = localStorage.getItem("robotPosition");
    if (!savedPosition) return;
    try {
      robotPosition.value = JSON.parse(savedPosition);
    } catch {
      /* invalid saved position */
    }
  }

  onBeforeUnmount(() => {
    document.removeEventListener("mousemove", handleDrag);
    document.removeEventListener("mouseup", stopDrag);
  });

  return {
    robotButton,
    robotPosition,
    isDragging,
    hasMoved,
    startDrag,
    restorePosition,
  };
}
