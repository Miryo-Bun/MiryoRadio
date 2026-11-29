
from pathlib import Path

print("=== MiryoRadio — Создатель списка станций ===")
print("Вводи название и ссылку на радиостанцию.")
print("Чтобы закончить, введи «стоп» вместо названия.\n")

stations = []

while True:
    name = input("Название радиостанции: ").strip()

    if name.lower() == "стоп":
        break

    if not name:
        print("Название не может быть пустым.\n")
        continue

    url = input("Ссылка на поток: ").strip()

    if not url:
        print("Ссылка не может быть пустой.\n")
        continue

    stations.append((url, name))
    print(f"Добавлена станция: {name}\n")

if not stations:
    print("Список пуст. Файл не создан.")
else:
    filename = input("Название файла (без .md): ").strip()

    if not filename:
        filename = "stations"

    if not filename.endswith(".md"):
        filename += ".md"

    content = "\n".join(
        f"[{url}] - {name}"
        for url, name in stations
    )

    Path(filename).write_text(content + "\n", encoding="utf-8")

    print(f"\nГотово! Создан файл: {filename}")
    print(f"Количество станций: {len(stations)}")

