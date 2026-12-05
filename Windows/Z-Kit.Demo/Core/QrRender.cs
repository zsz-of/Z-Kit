using System.Runtime.InteropServices.WindowsRuntime;
using Microsoft.UI.Xaml.Media.Imaging;

namespace ZKit.Demo.Core;

/// <summary>把 Rust 核心返回的模块矩阵渲染成白底、带 4 模块静区的二维码位图。</summary>
public static class QrRender
{
    public static WriteableBitmap FromMatrix(ZKitRepository.QrMatrix matrix, int modulePx = 8)
    {
        var width = matrix.Width;
        var modules = matrix.Modules;
        if (width <= 0 || modules.Count != width * width)
            throw new InvalidOperationException("二维码矩阵无效");

        int quiet = 4 * modulePx;
        int size = (width + 8) * modulePx;
        var bitmap = new WriteableBitmap(size, size);
        using var stream = bitmap.PixelBuffer.AsStream();
        var pixels = new byte[size * size * 4];

        for (int y = 0; y < size; y++)
        {
            int my = (y - quiet) / modulePx;
            bool rowIn = y >= quiet && y < size - quiet && my >= 0 && my < width;
            for (int x = 0; x < size; x++)
            {
                int mx = (x - quiet) / modulePx;
                bool dark = rowIn && x >= quiet && x < size - quiet && mx < width
                            && modules[my * width + mx] == 1;
                byte v = dark ? (byte)0 : (byte)0xFF;
                int i = (y * size + x) * 4;
                pixels[i] = v;
                pixels[i + 1] = v;
                pixels[i + 2] = v;
                pixels[i + 3] = 0xFF;
            }
        }
        stream.Write(pixels, 0, pixels.Length);
        return bitmap;
    }
}
